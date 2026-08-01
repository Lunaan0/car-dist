package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.entity.domain.*;
import com.ruoyi.backend.entity.dto.PaymentCreateDTO;
import com.ruoyi.backend.entity.dto.PaymentRefundDTO;
import com.ruoyi.backend.entity.vo.PaymentTransactionVO;
import com.ruoyi.backend.enums.*;
import com.ruoyi.backend.mapper.*;
import com.ruoyi.backend.service.CarPaymentEnvironmentResolver;
import com.ruoyi.backend.service.ICartService;
import com.ruoyi.backend.service.IUniversalPaymentService;
import com.ruoyi.backend.service.payment.DisabledPaymentChannel;
import com.ruoyi.backend.service.payment.PaymentChannel;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 所有用户收款订单共用的支付编排服务。
 *
 * <p>订单适配逻辑集中在本类，是因为当前七种订单使用不同的表结构和状态编码。渠道代码则通过
 * {@link PaymentChannel} 独立扩展，新增支付方式不应修改任何订单的金额、权限或状态规则。</p>
 */
@Service
@RequiredArgsConstructor
public class UniversalPaymentServiceImpl implements IUniversalPaymentService {
    private static final String PENDING = "PENDING";
    private static final String PAID = "PAID";
    private static final String REFUNDING = "REFUNDING";
    private static final String REFUNDED = "REFUNDED";
    private static final DateTimeFormatter NO_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private final PaymentTransactionMapper transactionMapper;
    private final PaymentRefundMapper refundMapper;
    private final DistOrderMapper carOrderMapper;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final CarOrderRepaymentRecordMapper repaymentMapper;
    private final DistAccessoryOrderMapper accessoryOrderMapper;
    private final DistChargingOrderMapper chargingOrderMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistRescueOrderMapper rescueOrderMapper;
    private final CarInsurancePolicyMapper insurancePolicyMapper;
    private final ICartService cartService;
    private final CarPaymentEnvironmentResolver environmentResolver;
    private final List<PaymentChannel> channelList;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PaymentTransactionVO create(Long payerUserId, PaymentCreateDTO dto) {
        PaymentBizType bizType = PaymentBizType.fromCode(dto.getBizType());
        PaymentMethod method = PaymentMethod.fromCode(dto.getPaymentMethod());
        Target target = resolveTarget(payerUserId, bizType, dto.getBizId());
        PaymentTransaction existing = latest(bizType, dto.getBizId());
        if (existing != null && PENDING.equals(existing.getStatus())) return toVo(existing);
        if (existing != null && PAID.equals(existing.getStatus())) throw new ServiceException("该订单已支付");

        PaymentTransaction transaction = new PaymentTransaction();
        transaction.setTradeNo(nextNo("PT"));
        transaction.setBizType(bizType.getCode());
        transaction.setBizId(dto.getBizId());
        transaction.setBizNo(target.bizNo());
        transaction.setPayerUserId(payerUserId);
        transaction.setPaymentMethod(method.getCode());
        transaction.setPaymentEnvironment(environmentResolver.resolve().getValue());
        transaction.setAmountCents(target.amountCents());
        transaction.setStatus(PENDING);
        channel(method).create(transaction);
        try {
            if (transactionMapper.insert(transaction) != 1) {
                throw new ServiceException("创建支付交易失败");
            }
        } catch (DuplicateKeyException exception) {
            // 同一业务订单只允许存在一笔待支付交易；并发请求命中唯一键后返回已创建的交易。
            PaymentTransaction pending = latestPending(bizType, dto.getBizId());
            if (pending == null) {
                throw exception;
            }
            return toVo(pending);
        }
        return toVo(transaction);
    }

    @Override
    public PaymentTransactionVO getLatest(Long payerUserId, String bizType, Long bizId) {
        PaymentBizType type = PaymentBizType.fromCode(bizType);
        resolveTarget(payerUserId, type, bizId);
        PaymentTransaction transaction = latest(type, bizId);
        return transaction == null ? null : toVo(transaction);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmMock(Long payerUserId, String tradeNo) {
        PaymentTransaction transaction = requireTransaction(payerUserId, tradeNo);
        if (PAID.equals(transaction.getStatus())) return;
        if (!PENDING.equals(transaction.getStatus())) throw new ServiceException("当前交易不能确认支付成功");
        if (!PaymentEnvironment.MOCK.getValue().equals(transaction.getPaymentEnvironment())
            || !PaymentMethod.WECHAT.getCode().equals(transaction.getPaymentMethod())) {
            throw new ServiceException("仅微信 Mock 交易可模拟支付成功");
        }
        LocalDateTime paidTime = LocalDateTime.now();
        if (transactionMapper.update(null, new LambdaUpdateWrapper<PaymentTransaction>()
            .eq(PaymentTransaction::getId, transaction.getId()).eq(PaymentTransaction::getStatus, PENDING)
            .set(PaymentTransaction::getStatus, PAID).set(PaymentTransaction::getPaidTime, paidTime)
            .set(PaymentTransaction::getResponsePayload, "{\"tradeState\":\"SUCCESS\"}")) != 1) {
            throw new ServiceException("支付交易状态已变化，请刷新后重试");
        }
        markPaid(PaymentBizType.fromCode(transaction.getBizType()), transaction.getBizId(), paidTime);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refund(Long payerUserId, String tradeNo, PaymentRefundDTO dto) {
        PaymentTransaction transaction = requireTransaction(payerUserId, tradeNo);
        if (!PAID.equals(transaction.getStatus())) throw new ServiceException("仅已支付交易可以退款");
        if (!Objects.equals(transaction.getAmountCents(), dto.getAmountCents())) {
            throw new ServiceException("当前仅支持整单退款，退款金额必须与实际支付金额一致");
        }
        assertRefundable(PaymentBizType.fromCode(transaction.getBizType()), transaction.getBizId());
        // 渠道退款属于不可由数据库事务回滚的外部副作用，必须在调用前完成业务单可退款校验。
        // 否则已交付购车订单会出现渠道已退款、随后订单状态回滚失败的资金与业务状态不一致。
        channel(PaymentMethod.fromCode(transaction.getPaymentMethod())).refund(transaction);
        if (transactionMapper.update(null, new LambdaUpdateWrapper<PaymentTransaction>()
            .eq(PaymentTransaction::getId, transaction.getId()).eq(PaymentTransaction::getStatus, PAID)
            .set(PaymentTransaction::getStatus, REFUNDING)) != 1) throw new ServiceException("支付交易状态已变化");
        PaymentRefund refund = new PaymentRefund();
        refund.setTransactionId(transaction.getId()); refund.setRefundNo(nextNo("PR"));
        refund.setAmountCents(dto.getAmountCents()); refund.setReason(dto.getReason().trim()); refund.setStatus("PROCESSING");
        if (refundMapper.insert(refund) != 1) throw new ServiceException("创建退款流水失败");
        rollbackPaid(PaymentBizType.fromCode(transaction.getBizType()), transaction.getBizId());
        refund.setStatus("SUCCESS");
        if (refundMapper.updateById(refund) != 1 || transactionMapper.update(null, new LambdaUpdateWrapper<PaymentTransaction>()
            .eq(PaymentTransaction::getId, transaction.getId()).eq(PaymentTransaction::getStatus, REFUNDING)
            .set(PaymentTransaction::getStatus, REFUNDED).set(PaymentTransaction::getRefundedTime, LocalDateTime.now())) != 1) {
            throw new ServiceException("更新退款结果失败");
        }
    }

    private Target resolveTarget(Long payerUserId, PaymentBizType type, Long id) {
        if (payerUserId == null) throw new ServiceException("请先登录后再支付");
        return switch (type) {
            case CAR_ORDER -> carTarget(payerUserId, id);
            case CAR_REPAYMENT -> repaymentTarget(payerUserId, id);
            case ACCESSORY_ORDER -> accessoryTarget(payerUserId, id);
            case CHARGING_ORDER -> chargingTarget(payerUserId, id);
            case MAINTENANCE_ORDER -> maintenanceTarget(payerUserId, id);
            case RESCUE_ORDER -> rescueTarget(payerUserId, id);
            case INSURANCE_POLICY -> insuranceTarget(payerUserId, id);
        };
    }

    private Target carTarget(Long userId, Long id) {
        CarOrder order = require(carOrderMapper.selectById(id), "购车订单不存在");
        if (!Objects.equals(userId, order.getUserId()) && !Objects.equals(userId, order.getCustomerUserId())) throw new ServiceException("无权支付该购车订单");
        long amount = order.getTotalAmount() == null ? 0L : order.getTotalAmount();
        if (PaymentType.LOAN.equals(order.getPaymentType())) {
            CarOrderInfo info = require(carOrderInfoMapper.selectById(id), "购车订单缺少价格快照"); amount = info.getDownPaymentCents() == null ? 0L : info.getDownPaymentCents();
        }
        return target(order.getOrderNo(), amount);
    }
    private Target repaymentTarget(Long userId, Long id) {
        CarOrderRepaymentRecord record = require(repaymentMapper.selectById(id), "还款记录不存在");
        CarOrder order = require(carOrderMapper.selectById(record.getOrderId()), "关联购车订单不存在"); assertCarOwner(userId, order);
        long due = value(record.getDueAmountCents()), discount = value(record.getDiscountCents()); return target(order.getOrderNo() + "-" + record.getPeriodNo(), Math.max(0, due - discount));
    }
    private Target accessoryTarget(Long userId, Long id) {
        DistAccessoryOrder order = require(accessoryOrderMapper.selectById(id), "配件订单不存在");
        assertOwner(userId, order.getUserId());
        if (!OrderStatus.WAIT_PAY.getCode().equals(order.getOrderStatus())) {
            throw new ServiceException("当前订单不可支付");
        }
        if (order.getPaymentExpireTime() != null && !order.getPaymentExpireTime().isAfter(LocalDateTime.now())) {
            throw new ServiceException("订单已超时取消，请重新下单");
        }
        return target(order.getOrderNo(), cents(order.getPayAmount()));
    }
    private Target chargingTarget(Long userId, Long id) {
        DistChargingOrder order = require(chargingOrderMapper.selectById(id), "充电订单不存在");
        assertOwner(userId, order.getUserId());
        if (!OrderStatus.COMPLETED.equals(order.getOrderStatus())) {
            throw new ServiceException("充电结束结算后才能支付");
        }
        if (!PayStatus.UNPAID.equals(order.getPayStatus())) {
            throw new ServiceException("该充电订单已结清，请勿重复支付");
        }
        if (order.getTotalAmount() == null || order.getTotalAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ServiceException("零金额充电订单无需支付，请刷新订单状态");
        }
        return target(order.getOrderNo(), cents(order.getTotalAmount()));
    }
    private Target maintenanceTarget(Long userId, Long id) {
        DistMaintenanceOrder order = require(maintenanceOrderMapper.selectById(id), "维保订单不存在");
        assertOwner(userId, order.getUserId());
        if (!"3".equals(order.getOrderStatus()) || !"0".equals(order.getPayStatus())) {
            throw new ServiceException("仅已完成且未支付的维保订单可以支付");
        }
        return target(order.getOrderNo(), cents(order.getTotalAmount()));
    }
    private Target rescueTarget(Long userId, Long id) {
        DistRescueOrder order = require(rescueOrderMapper.selectById(id), "救援订单不存在");
        assertOwner(userId, order.getUserId());
        if (!RescueOrderStatus.COMPLETED.getCode().equals(order.getOrderStatus())
            || !"0".equals(order.getPayStatus())) {
            throw new ServiceException("仅已完成且未支付的救援订单可以支付");
        }
        return target(order.getOrderNo(), cents(order.getTotalAmount()));
    }
    private Target insuranceTarget(Long userId, Long id) { CarInsurancePolicy policy=require(insurancePolicyMapper.selectById(id),"保单不存在"); CarOrder order=require(carOrderMapper.selectById(policy.getOrderId()),"关联购车订单不存在"); assertCarOwner(userId,order); return target(policy.getPolicyNo()==null?"INS"+policy.getId():policy.getPolicyNo(),value(policy.getPremiumCents())); }

    private void markPaid(PaymentBizType type, Long id, LocalDateTime time) {
        int rows = switch(type) {
            case CAR_ORDER -> carOrderMapper.update(null,new LambdaUpdateWrapper<CarOrder>().eq(CarOrder::getId,id).isNull(CarOrder::getOrderPaidTime).isNull(CarOrder::getDeliveredTime).ne(CarOrder::getOrderStatus,CarOrderStatus.CANCELED).set(CarOrder::getOrderPaidTime,time).set(CarOrder::getOrderStatus,CarOrderStatus.PROCESSING));
            case CAR_REPAYMENT -> repaymentMapper.update(null,new LambdaUpdateWrapper<CarOrderRepaymentRecord>().eq(CarOrderRepaymentRecord::getId,id).eq(CarOrderRepaymentRecord::getStatus,"unpaid").set(CarOrderRepaymentRecord::getStatus,"paid").set(CarOrderRepaymentRecord::getPaidTime,time));
            case ACCESSORY_ORDER -> markAccessoryPaid(id, time);
            case CHARGING_ORDER -> chargingOrderMapper.update(null,new LambdaUpdateWrapper<DistChargingOrder>().eq(DistChargingOrder::getId,id).eq(DistChargingOrder::getPayStatus,PayStatus.UNPAID).set(DistChargingOrder::getPayStatus,PayStatus.PAID).set(DistChargingOrder::getPayWay,PayWay.WECHAT).set(DistChargingOrder::getPayTime,time));
            case MAINTENANCE_ORDER -> maintenanceOrderMapper.update(null,new LambdaUpdateWrapper<DistMaintenanceOrder>().eq(DistMaintenanceOrder::getId,id).eq(DistMaintenanceOrder::getPayStatus,"0").set(DistMaintenanceOrder::getPayStatus,"1"));
            case RESCUE_ORDER -> rescueOrderMapper.update(null,new LambdaUpdateWrapper<DistRescueOrder>().eq(DistRescueOrder::getId,id).eq(DistRescueOrder::getPayStatus,"0").set(DistRescueOrder::getPayStatus,"1").set(DistRescueOrder::getPayWay,"wechat").set(DistRescueOrder::getPaidTime,time));
            case INSURANCE_POLICY -> insurancePolicyMapper.update(null,new LambdaUpdateWrapper<CarInsurancePolicy>().eq(CarInsurancePolicy::getId,id).eq(CarInsurancePolicy::getPayStatus,"0").set(CarInsurancePolicy::getPayStatus,"1").set(CarInsurancePolicy::getPaidTime,time));
        }; if(rows!=1) throw new ServiceException("业务订单状态已变化，不能确认支付");
    }
    private int markAccessoryPaid(Long orderId, LocalDateTime paidTime) {
        DistAccessoryOrder order = require(accessoryOrderMapper.selectById(orderId), "配件订单不存在");
        int rows = accessoryOrderMapper.update(null, new LambdaUpdateWrapper<DistAccessoryOrder>()
            .eq(DistAccessoryOrder::getId, orderId)
            .eq(DistAccessoryOrder::getOrderStatus, 0)
            .and(w -> w.isNull(DistAccessoryOrder::getPaymentExpireTime)
                .or().gt(DistAccessoryOrder::getPaymentExpireTime, paidTime))
            .set(DistAccessoryOrder::getOrderStatus, 1)
            .set(DistAccessoryOrder::getPaidAt, paidTime)
            .set(DistAccessoryOrder::getPayType, 0));
        if (rows == 1) {
            // Only delete entries still locked by this order; newer cart data remains untouched.
            cartService.removeOrderItems(orderId, order.getUserId());
        }
        return rows;
    }

    private void rollbackPaid(PaymentBizType type, Long id) {
        int rows = switch(type) {
            case CAR_ORDER -> carOrderMapper.update(null,new LambdaUpdateWrapper<CarOrder>().eq(CarOrder::getId,id).isNull(CarOrder::getDeliveredTime).isNotNull(CarOrder::getOrderPaidTime).eq(CarOrder::getOrderStatus,CarOrderStatus.PROCESSING).set(CarOrder::getOrderPaidTime,null).set(CarOrder::getOrderStatus,CarOrderStatus.PENDING));
            case CAR_REPAYMENT -> repaymentMapper.update(null,new LambdaUpdateWrapper<CarOrderRepaymentRecord>().eq(CarOrderRepaymentRecord::getId,id).eq(CarOrderRepaymentRecord::getStatus,"paid").set(CarOrderRepaymentRecord::getStatus,"unpaid").set(CarOrderRepaymentRecord::getPaidTime,null));
            case ACCESSORY_ORDER -> accessoryOrderMapper.update(null,new LambdaUpdateWrapper<DistAccessoryOrder>().eq(DistAccessoryOrder::getId,id).eq(DistAccessoryOrder::getOrderStatus,1).set(DistAccessoryOrder::getOrderStatus,0).set(DistAccessoryOrder::getPaidAt,null));
            case CHARGING_ORDER -> chargingOrderMapper.update(null,new LambdaUpdateWrapper<DistChargingOrder>().eq(DistChargingOrder::getId,id).eq(DistChargingOrder::getPayStatus,PayStatus.PAID).set(DistChargingOrder::getPayStatus,PayStatus.UNPAID).set(DistChargingOrder::getPayTime,null));
            case MAINTENANCE_ORDER -> maintenanceOrderMapper.update(null,new LambdaUpdateWrapper<DistMaintenanceOrder>().eq(DistMaintenanceOrder::getId,id).eq(DistMaintenanceOrder::getPayStatus,"1").set(DistMaintenanceOrder::getPayStatus,"0"));
            case RESCUE_ORDER -> rescueOrderMapper.update(null,new LambdaUpdateWrapper<DistRescueOrder>().eq(DistRescueOrder::getId,id).eq(DistRescueOrder::getPayStatus,"1").set(DistRescueOrder::getPayStatus,"0").set(DistRescueOrder::getPaidTime,null));
            case INSURANCE_POLICY -> insurancePolicyMapper.update(null,new LambdaUpdateWrapper<CarInsurancePolicy>().eq(CarInsurancePolicy::getId,id).eq(CarInsurancePolicy::getPayStatus,"1").set(CarInsurancePolicy::getPayStatus,"0").set(CarInsurancePolicy::getPaidTime,null));
        }; if(rows!=1) throw new ServiceException("业务订单状态已变化，不能退款");
    }

    /**
     * 在调用不可回滚的支付渠道前校验业务单仍可退款。
     *
     * <p>目前只有购车订单在支付后可能进入交付链路；一旦实车已交付，不能再由支付模块发起退款。
     * 其余业务单的最终并发状态裁决仍由 {@link #rollbackPaid(PaymentBizType, Long)} 的条件更新负责。</p>
     */
    private void assertRefundable(PaymentBizType type, Long id) {
        if (type != PaymentBizType.CAR_ORDER) {
            return;
        }
        CarOrder order = require(carOrderMapper.selectById(id), "购车订单不存在");
        if (order.getDeliveredTime() != null) {
            throw new ServiceException("车辆已交付，不能在支付模块直接退款");
        }
    }

    private PaymentChannel channel(PaymentMethod method) { return channelList.stream().filter(c->c.getMethod()==method).findFirst().orElseGet(()->new DisabledPaymentChannel(method)); }
    private PaymentTransaction latest(PaymentBizType type,Long id){return transactionMapper.selectOne(new LambdaQueryWrapper<PaymentTransaction>().eq(PaymentTransaction::getBizType,type.getCode()).eq(PaymentTransaction::getBizId,id).orderByDesc(PaymentTransaction::getId).last("LIMIT 1"),false);}
    private PaymentTransaction latestPending(PaymentBizType type,Long id){return transactionMapper.selectOne(new LambdaQueryWrapper<PaymentTransaction>().eq(PaymentTransaction::getBizType,type.getCode()).eq(PaymentTransaction::getBizId,id).eq(PaymentTransaction::getStatus,PENDING).orderByDesc(PaymentTransaction::getId).last("LIMIT 1"),false);}
    private PaymentTransaction requireTransaction(Long userId,String no){PaymentTransaction t=transactionMapper.selectOne(new LambdaQueryWrapper<PaymentTransaction>().eq(PaymentTransaction::getTradeNo,no).eq(PaymentTransaction::getPayerUserId,userId).last("LIMIT 1"));if(t==null)throw new ServiceException("支付交易不存在");return t;}
    private PaymentTransactionVO toVo(PaymentTransaction t){PaymentTransactionVO v=new PaymentTransactionVO();v.setId(t.getId());v.setTradeNo(t.getTradeNo());v.setBizType(t.getBizType());v.setBizId(t.getBizId());v.setBizNo(t.getBizNo());v.setPaymentMethod(t.getPaymentMethod());v.setPaymentEnvironment(t.getPaymentEnvironment());v.setAmountCents(t.getAmountCents());v.setStatus(t.getStatus());v.setPaidTime(t.getPaidTime());v.setRefundedTime(t.getRefundedTime());return v;}
    private String nextNo(String p){return p+NO_TIME.format(LocalDateTime.now())+UUID.randomUUID().toString().replace("-","").substring(0,8).toUpperCase();}
    private Target target(String no,long amount){if(amount<=0)throw new ServiceException("订单应付金额必须大于0");return new Target(no,amount);}
    private long cents(BigDecimal amount){try{return amount==null?0:amount.movePointRight(2).longValueExact();}catch(ArithmeticException e){throw new ServiceException("订单金额精度不合法");}}
    private long value(Long value){return value==null?0:value;}
    private void assertOwner(Long actual,Long expected){if(!Objects.equals(actual,expected))throw new ServiceException("无权支付该订单");}
    private void assertCarOwner(Long user,CarOrder order){if(!Objects.equals(user,order.getUserId())&&!Objects.equals(user,order.getCustomerUserId()))throw new ServiceException("无权支付该购车订单");}
    private <T>T require(T value,String message){if(value==null)throw new ServiceException(message);return value;}
    private record Target(String bizNo,long amountCents){}
}
