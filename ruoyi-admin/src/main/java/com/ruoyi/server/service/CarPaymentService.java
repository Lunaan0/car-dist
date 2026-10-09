package com.ruoyi.server.service;

import com.ruoyi.server.support.*;


import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.domain.CarPayment;
import com.ruoyi.server.entity.domain.CarPaymentRefund;
import com.ruoyi.server.entity.dto.CarPaymentRefundDTO;
import com.ruoyi.server.entity.vo.CarPaymentVO;
import com.ruoyi.server.enums.CarPaymentStatus;
import com.ruoyi.server.enums.PaymentEnvironment;
import com.ruoyi.server.enums.PaymentType;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.mapper.CarPaymentMapper;
import com.ruoyi.server.mapper.CarPaymentRefundMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DuplicateKeyException;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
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
        // 新车和二手车订单进入分阶段流程后，都不能从历史整单支付入口绕过定金确认。
        // 旧数据中 orderType/stage 为空的订单仍保留兼容能力。
        if (order.getDepositAmountCents() != null
            || (List.of("new_car", "used_car").contains(order.getOrderType()) && StringUtils.hasText(order.getPurchaseStage()))) {
            throw new ServiceException("当前购车订单须通过定金和尾款分阶段支付，不能发起历史整单支付");
        }
        if (order.getOrderPaidTime() != null) {
            throw new ServiceException("订单已确认收款，无需重复发起支付");
        }
        Long amountCents = resolvePayAmount(order);
        PaymentEnvironment environment = requireMockEnvironment();
        CarPayment existing = findLatest(orderId);
        if (existing != null && CarPaymentStatus.PENDING.name().equals(existing.getStatus())) {
            // 一个订单只能保留一笔待支付渠道流水，避免前端重复点击生成多笔可成功的交易。
            assertSameEnvironment(environment, existing);
            return toVo(existing);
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
        try {
            if (paymentMapper.insert(payment) != 1) {
                throw new ServiceException("创建支付流水失败");
            }
        } catch (DuplicateKeyException exception) {
            // 数据库按订单约束唯一 PENDING 流水；并发请求失败后读取胜出的流水，不能再次调用支付渠道。
            CarPayment concurrent = findPending(orderId);
            if (concurrent == null) {
                throw exception;
            }
            assertSameEnvironment(environment, concurrent);
            return toVo(concurrent);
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
        requireMockEnvironment();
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
        requireMockEnvironment();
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

    private CarPayment findPending(Long orderId) {
        return paymentMapper.selectOne(new LambdaQueryWrapper<CarPayment>()
            .eq(CarPayment::getCarOrderId, orderId)
            .eq(CarPayment::getStatus, CarPaymentStatus.PENDING.name())
            .orderByDesc(CarPayment::getId)
            // 唯一键冲突后必须使用当前读，避免事务早先建立的快照看不到并发胜出的已提交流水。
            .last("LIMIT 1 FOR UPDATE"), false);
    }

    /** 旧购车支付服务只实现 Mock 渠道，生产配置下必须在读取或改变历史流水前直接拒绝。 */
    private PaymentEnvironment requireMockEnvironment() {
        PaymentEnvironment environment = environmentResolver.resolve();
        if (environment != PaymentEnvironment.MOCK) {
            throw new ServiceException("微信支付生产通道尚未完成商户凭证和回调验签配置，当前不能执行交易");
        }
        return environment;
    }

    private void assertSameEnvironment(PaymentEnvironment environment, CarPayment payment) {
        if (!environment.getValue().equals(payment.getPaymentEnvironment())) {
            throw new ServiceException("待支付交易属于其他支付环境，请先关闭旧交易后重试");
        }
    }

    private Long resolvePayAmount(CarOrder order) {
        if (PaymentType.LOAN.equals(order.getPaymentType())) {
            CarOrderInfo info = orderInfoMapper.selectById(order.getId());
            Long upfront = info == null ? null : (info.getUpfrontPaymentCents() != null
                ? info.getUpfrontPaymentCents() : info.getDownPaymentCents());
            if (upfront == null || upfront <= 0) {
                throw new ServiceException("贷款订单缺少有效购车需自付金额，不能发起支付");
            }
            return upfront;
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
