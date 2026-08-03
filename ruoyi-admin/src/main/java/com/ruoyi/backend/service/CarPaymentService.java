package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarPayment;
import com.ruoyi.backend.entity.domain.CarPaymentRefund;
import com.ruoyi.backend.entity.dto.CarPaymentRefundDTO;
import com.ruoyi.backend.entity.vo.CarPaymentVO;
import com.ruoyi.backend.enums.CarPaymentStatus;
import com.ruoyi.backend.enums.PaymentEnvironment;
import com.ruoyi.backend.enums.PaymentType;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.CarPaymentMapper;
import com.ruoyi.backend.mapper.CarPaymentRefundMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/** 购车款的 Mock 支付实现。 */
@Service
@RequiredArgsConstructor
public class CarPaymentService {

    private static final String CHANNEL_WECHAT = "wechat";
    private static final DateTimeFormatter TRADE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private final DistOrderMapper orderMapper;
    private final CarOrderInfoMapper orderInfoMapper;
    private final CarPaymentMapper paymentMapper;
    private final CarPaymentRefundMapper refundMapper;
    private final CarPaymentEnvironmentResolver environmentResolver;
    private final IOrderService orderService;

    @Transactional(rollbackFor = Exception.class)
    public CarPaymentVO createOrGetPendingPayment(Long orderId) {
        CarOrder order = requireOrder(orderId);
        if (order.getDepositAmountCents() != null) {
            throw new ServiceException("当前购车订单须通过定金和尾款分阶段支付，不能发起历史整单支付");
        }
        if (order.getOrderPaidTime() != null) {
            throw new ServiceException("订单已确认收款，无需重复发起支付");
        }
        Long amountCents = resolvePayAmount(order);
        CarPayment existing = findLatest(orderId);
        if (existing != null && CarPaymentStatus.PENDING.name().equals(existing.getStatus())) {
            // 一个订单只能保留一笔待支付渠道流水，避免前端重复点击生成多笔可成功的交易。
            return toVo(existing);
        }

        PaymentEnvironment environment = environmentResolver.resolve();
        if (environment != PaymentEnvironment.MOCK) {
            // 不能把“切到生产环境”误解为可以在未接入证书和回调验签前真实扣款。
            throw new ServiceException("微信支付生产通道尚未完成商户凭证和回调验签配置，当前不能发起交易");
        }

        CarPayment payment = new CarPayment();
        payment.setCarOrderId(order.getId());
        payment.setOrderNo(order.getOrderNo());
        payment.setTradeNo(nextTradeNo("MOCK"));
        payment.setChannel(CHANNEL_WECHAT);
        payment.setPaymentEnvironment(environment.getValue());
        payment.setAmountCents(amountCents);
        payment.setStatus(CarPaymentStatus.PENDING.name());
        payment.setRequestPayload("{\"mode\":\"mock\"}");
        payment.setResponsePayload("{\"tradeState\":\"NOTPAY\"}");
        if (paymentMapper.insert(payment) != 1) {
            throw new ServiceException("创建支付流水失败");
        }
        return toVo(payment);
    }

    public CarPaymentVO getLatestPayment(Long orderId) {
        requireOrder(orderId);
        CarPayment payment = findLatest(orderId);
        return payment == null ? null : toVo(payment);
    }

    @Transactional(rollbackFor = Exception.class)
    public void confirmMockPayment(Long orderId) {
        CarPayment payment = requireLatestPayment(orderId);
        if (CarPaymentStatus.PAID.name().equals(payment.getStatus())) {
            return;
        }
        if (!PaymentEnvironment.MOCK.getValue().equals(payment.getPaymentEnvironment())) {
            throw new ServiceException("仅 Mock 环境交易可手动模拟支付成功");
        }
        if (!CarPaymentStatus.PENDING.name().equals(payment.getStatus())) {
            throw new ServiceException("当前支付流水不能模拟支付成功");
        }
        LocalDateTime paidTime = LocalDateTime.now();
        int rows = paymentMapper.update(null, new LambdaUpdateWrapper<CarPayment>()
            .eq(CarPayment::getId, payment.getId())
            .eq(CarPayment::getStatus, CarPaymentStatus.PENDING.name())
            .set(CarPayment::getStatus, CarPaymentStatus.PAID.name())
            .set(CarPayment::getPaidTime, paidTime)
            .set(CarPayment::getResponsePayload, "{\"tradeState\":\"SUCCESS\"}"));
        if (rows != 1) {
            throw new ServiceException("支付流水状态已变化，请刷新后重试");
        }
        // 渠道流水与订单收款状态必须同事务提交；任一更新失败都会回滚，避免出现“支付成功但订单不可交付”。
        orderService.confirmPaymentByChannel(orderId, paidTime);
    }

    @Transactional(rollbackFor = Exception.class)
    public void refund(Long orderId, CarPaymentRefundDTO dto) {
        CarPayment payment = requireLatestPayment(orderId);
        if (!CarPaymentStatus.PAID.name().equals(payment.getStatus())) {
            throw new ServiceException("仅已支付订单可以退款");
        }
        if (!payment.getAmountCents().equals(dto.getAmountCents())) {
            throw new ServiceException("购车款当前仅支持整单退款，退款金额必须与实际支付金额一致");
        }
        CarOrder order = requireOrder(orderId);
        if (order.getDeliveredTime() != null) {
            throw new ServiceException("车辆已交付，不能在支付模块直接退款");
        }
        if (!PaymentEnvironment.MOCK.getValue().equals(payment.getPaymentEnvironment())) {
            throw new ServiceException("真实微信退款尚未完成商户接口接入，当前不能发起退款");
        }
        if (paymentMapper.update(null, new LambdaUpdateWrapper<CarPayment>()
            .eq(CarPayment::getId, payment.getId())
            .eq(CarPayment::getStatus, CarPaymentStatus.PAID.name())
            .set(CarPayment::getStatus, CarPaymentStatus.REFUNDING.name())) != 1) {
            throw new ServiceException("支付流水状态已变化，请刷新后重试");
        }

        CarPaymentRefund refund = new CarPaymentRefund();
        refund.setPaymentId(payment.getId());
        refund.setRefundNo(nextTradeNo("REFUND"));
        refund.setAmountCents(dto.getAmountCents());
        refund.setReason(dto.getReason().trim());
        refund.setStatus("PROCESSING");
        if (refundMapper.insert(refund) != 1) {
            throw new ServiceException("创建退款流水失败");
        }

        // Mock 退款一旦成功即视为订单终止；退款、释放车辆和奖励冲正在同一事务中提交。
        orderService.cancelOrderAfterRefundByChannel(orderId, refund.getReason());
        refund.setStatus("SUCCESS");
        if (paymentMapper.update(null, new LambdaUpdateWrapper<CarPayment>()
            .eq(CarPayment::getId, payment.getId())
            .eq(CarPayment::getStatus, CarPaymentStatus.REFUNDING.name())
            .set(CarPayment::getStatus, CarPaymentStatus.REFUNDED.name())
            .set(CarPayment::getRefundedTime, LocalDateTime.now())) != 1
            || refundMapper.updateById(refund) != 1) {
            throw new ServiceException("更新退款结果失败");
        }
    }

    private CarOrder requireOrder(Long orderId) {
        CarOrder order = orderId == null ? null : orderMapper.selectById(orderId);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        return order;
    }

    private CarPayment requireLatestPayment(Long orderId) {
        CarPayment payment = findLatest(orderId);
        if (payment == null) {
            throw new ServiceException("订单尚未发起支付");
        }
        return payment;
    }

    private CarPayment findLatest(Long orderId) {
        return paymentMapper.selectOne(new LambdaQueryWrapper<CarPayment>()
            .eq(CarPayment::getCarOrderId, orderId)
            .orderByDesc(CarPayment::getId)
            .last("LIMIT 1"), false);
    }

    private Long resolvePayAmount(CarOrder order) {
        if (PaymentType.LOAN.equals(order.getPaymentType())) {
            CarOrderInfo info = orderInfoMapper.selectById(order.getId());
            if (info == null || info.getDownPaymentCents() == null || info.getDownPaymentCents() <= 0) {
                throw new ServiceException("贷款订单缺少有效首付金额，不能发起支付");
            }
            return info.getDownPaymentCents();
        }
        if (order.getTotalAmount() == null || order.getTotalAmount() <= 0) {
            throw new ServiceException("订单支付金额不合法");
        }
        return order.getTotalAmount();
    }

    private CarPaymentVO toVo(CarPayment payment) {
        CarPaymentVO vo = new CarPaymentVO();
        vo.setId(payment.getId());
        vo.setTradeNo(payment.getTradeNo());
        vo.setChannel(payment.getChannel());
        vo.setPaymentEnvironment(payment.getPaymentEnvironment());
        vo.setAmountCents(payment.getAmountCents());
        vo.setStatus(payment.getStatus());
        vo.setPaidTime(payment.getPaidTime());
        vo.setRefundedTime(payment.getRefundedTime());
        vo.setCreateTime(payment.getCreateTime() == null ? null
            : LocalDateTime.ofInstant(payment.getCreateTime().toInstant(), ZoneId.systemDefault()));
        return vo;
    }

    private String nextTradeNo(String prefix) {
        return prefix + TRADE_TIME_FORMATTER.format(LocalDateTime.now())
            + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
    }
}
