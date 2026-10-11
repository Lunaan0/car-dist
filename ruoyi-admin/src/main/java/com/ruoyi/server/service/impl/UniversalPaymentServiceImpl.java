package com.ruoyi.server.service.impl;

import com.ruoyi.server.support.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.server.entity.domain.*;
import com.ruoyi.server.entity.dto.PaymentCreateDTO;
import com.ruoyi.server.entity.dto.PaymentRefundDTO;
import com.ruoyi.server.entity.vo.PaymentTransactionVO;
import com.ruoyi.server.enums.*;
import com.ruoyi.server.mapper.*;
import com.ruoyi.server.service.IBusinessOutboxService;
import com.ruoyi.server.service.ICartService;
import com.ruoyi.server.service.IUniversalPaymentService;
import com.ruoyi.server.service.IDistFinanceCenterService;
import com.ruoyi.server.service.FinalPaymentReadinessService;
import com.ruoyi.server.service.PurchaseFeeFinalizationService;
import com.ruoyi.server.service.VehicleReservationService;
import com.ruoyi.server.service.SalesmanBusinessNotificationService;
import com.ruoyi.server.config.MoneyGatewayProperties;
import com.ruoyi.server.provider.money.MoneyChannel;
import com.ruoyi.server.provider.money.MoneyChannelRouter;
import com.ruoyi.server.provider.money.MoneyConfigurationRegistry;
import com.ruoyi.server.provider.money.ChannelUncertainException;
import com.ruoyi.server.service.MoneyPaymentExecutionService;
import com.ruoyi.server.service.MoneyRefundExecutionService;
import com.ruoyi.server.service.MoneyRefundPayoutInterlockService;
import com.ruoyi.server.mq.BusinessEventTypes;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 所有用户收款订单共用的支付编排服务。
 *
 * <p>订单适配逻辑集中在本类，是因为当前七种订单使用不同的表结构和状态编码。渠道代码由资金网关
 * 独立扩展，新增支付方式不应修改任何订单的金额、权限或状态规则。</p>
 */
@Service
@RequiredArgsConstructor
public class UniversalPaymentServiceImpl implements IUniversalPaymentService {
    private static final String PENDING = "PENDING";
    private static final String PAID = "PAID";
    private static final String REFUNDING = "REFUNDING";
    private static final String REFUNDED = "REFUNDED";
    private static final String CLOSED = "CLOSED";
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
    private final IBusinessOutboxService outboxService;
    private IDistFinanceCenterService financeCenterService;
    private final FinalPaymentReadinessService finalPaymentReadinessService;
    private final SalesmanBusinessNotificationService salesmanBusinessNotificationService;
    private VehicleReservationService vehicleReservationService;

    @Autowired
    void setVehicleReservationService(VehicleReservationService vehicleReservationService) {
        this.vehicleReservationService = vehicleReservationService;
    }

    private DistFinanceLedgerMapper financeLedgerMapper;
    private PlatformTransactionManager transactionManager;
    @Autowired private MoneyGatewayProperties moneyProperties;
    @Autowired private MoneyChannelRouter moneyRouter;
    @Autowired private MoneyPaymentExecutionService moneyExecution;
    @Autowired private MoneyRefundExecutionService refundExecution;
    @Autowired private MoneyRefundPayoutInterlockService refundPayoutInterlock;
    @Autowired private CarOrderCancellationMapper carCancellations;

    /** Keep the constructor contract stable for payment-channel extensions and focused unit tests. */
    @Autowired
    void setFinanceLedgerMapper(DistFinanceLedgerMapper financeLedgerMapper) {
        this.financeLedgerMapper = financeLedgerMapper;
    }

    @Autowired
    void setFinanceCenterService(IDistFinanceCenterService financeCenterService) {
        this.financeCenterService = financeCenterService;
    }

    @Autowired
    void setTransactionManager(PlatformTransactionManager transactionManager) {
        this.transactionManager = transactionManager;
    }

    @Override
    public PaymentTransactionVO create(Long payerUserId, PaymentCreateDTO dto) {
        if (moneyProperties == null || !moneyProperties.isEnabled()) {
            throw new ServiceException("统一支付网关尚未启用");
        }
        return createChannelPayment(payerUserId, dto);
    }

    private PaymentTransactionVO createChannelPayment(Long payerUserId, PaymentCreateDTO dto) {
        PaymentBizType type = PaymentBizType.fromCode(dto.getBizType());
        PaymentMethod method = PaymentMethod.fromCode(dto.getPaymentMethod());
        Target target = resolveTarget(payerUserId, type, dto.getBizId());
        if (target.zeroAmountSettlement()) {
            PaymentTransaction previous = latest(type, dto.getBizId());
            if (previous != null && PENDING.equals(previous.getStatus())) closeChannelPending(previous);
            return inTransaction(() -> {
                Target current = resolveTarget(payerUserId, type, dto.getBizId());
                if (!current.zeroAmountSettlement()) throw new ServiceException("结算金额已变化，请刷新");
                if (latestPending(type, dto.getBizId()) != null) throw new ServiceException("原支付交易尚未关闭，请刷新后重试");
                PaymentTransaction zero = new PaymentTransaction();
                zero.setTradeNo(nextNo("ZERO")); zero.setBizType(type.getCode()); zero.setBizId(dto.getBizId());
                zero.setBizNo(current.bizNo()); zero.setPayerUserId(payerUserId); zero.setAmountCents(0L);
                zero.setPaymentMethod("none"); zero.setPaymentEnvironment("internal");
                return settleZeroAmount(zero, type);
            });
        }
        MoneyChannelRouter.Selection selection = moneyRouter.select(method, MoneyConfigurationRegistry.Purpose.PAYMENT);
        PaymentTransaction pending = latest(type, dto.getBizId());
        if (pending != null && PENDING.equals(pending.getStatus())) {
            assertOwner(payerUserId, pending.getPayerUserId());
            boolean reuse = method.getCode().equals(pending.getPaymentMethod())
                && selection.profileId().equals(pending.getChannelProfileId())
                && Objects.equals(target.amountCents(), pending.getAmountCents())
                && pending.getExpiresAt() != null && pending.getExpiresAt().isAfter(LocalDateTime.now());
            if (!reuse) closeChannelPending(pending);
        }
        PaymentTransactionVO prepared = inTransaction(() -> prepareChannelPayment(payerUserId, dto, type, method, selection));
        if (PAID.equals(prepared.getStatus()) || "mock".equals(prepared.getPaymentEnvironment())) return prepared;
        MoneyChannel.PaymentLaunch launch = moneyExecution.create(prepared.getId(), payerUserId);
        prepared.setProvider(launch.provider());
        prepared.setOrderInfo(launch.orderInfo());
        return prepared;
    }

    /** 此段只有本地操作，提交之后才能获取/重发 SDK 参数。 */
    private PaymentTransactionVO prepareChannelPayment(Long userId, PaymentCreateDTO dto, PaymentBizType type,
        PaymentMethod method, MoneyChannelRouter.Selection selection) {
        // 创建与取消争用订单锁；不能在取消已提交后继续使用锁前旧快照签发新支付单。
        if(isCarPayment(type)) require(carOrderMapper.selectByIdForUpdate(dto.getBizId()),"购车订单不存在");
        Target target = resolveTarget(userId, type, dto.getBizId());
        PaymentTransaction existing = latest(type, dto.getBizId());
        if (existing != null && PENDING.equals(existing.getStatus())) {
            if (!Objects.equals(existing.getPayerUserId(), userId)
                || !Objects.equals(existing.getPaymentMethod(), method.getCode())
                || !Objects.equals(existing.getChannelProfileId(), selection.profileId())
                || !Objects.equals(existing.getAmountCents(), target.amountCents())) {
                throw new ServiceException("支付请求已变化，请刷新后重试");
            }
            return toVo(existing);
        }
        if (existing != null && (PAID.equals(existing.getStatus()) || REFUNDING.equals(existing.getStatus()))) {
            throw new ServiceException("该订单已付款或退款处理中");
        }
        if (type == PaymentBizType.CAR_DEPOSIT && vehicleReservationService != null) {
            vehicleReservationService.reserveForOrder(dto.getBizId(), false);
        }
        PaymentTransaction transaction = new PaymentTransaction();
        transaction.setTradeNo(nextNo("PT"));
        transaction.setBizType(type.getCode());
        transaction.setBizId(dto.getBizId());
        transaction.setBizNo(target.bizNo());
        transaction.setPayerUserId(userId);
        transaction.setAmountCents(target.amountCents());
        transaction.setPaymentMethod(method.getCode());
        moneyRouter.snapshot(transaction, selection);
        if (target.zeroAmountSettlement()) return settleZeroAmount(transaction, type);
        transaction.setStatus(PENDING);
        transaction.setBusinessSettled(false);
        transaction.setExpiresAt(LocalDateTime.now().plusMinutes(15));
        try {
            if (transactionMapper.insert(transaction) != 1) throw new ServiceException("创建支付流水失败");
        } catch (DuplicateKeyException ex) {
            // 本次事务回滚后客户端可按业务单重新读取胜出的待支付流水。
            throw new ServiceException("已有支付请求正在创建，请刷新后重试");
        }
        if (type == PaymentBizType.CAR_DEPOSIT) assertDepositTransactionSnapshot(dto.getBizId(), transaction);
        if (type == PaymentBizType.CAR_FINAL_PAYMENT) assertFinalPaymentTransactionSnapshot(dto.getBizId(), transaction);
        return toVo(transaction);
    }

    private void closeChannelPending(PaymentTransaction pending) {
        if ("mock".equals(pending.getPaymentEnvironment())) {
            inTransaction(() -> {
                transactionMapper.update(null, new LambdaUpdateWrapper<PaymentTransaction>()
                    .eq(PaymentTransaction::getId, pending.getId()).eq(PaymentTransaction::getStatus, PENDING)
                    .set(PaymentTransaction::getStatus, CLOSED));
                return null;
            });
            return;
        }
        MoneyChannel.PaymentResult result = moneyExecution.close(pending.getId());
        applyChannelFact(pending.getId(), result);
        if (result.state() != MoneyChannel.PaymentState.CLOSED) throw new ServiceException("原交易已支付，请刷新订单");
    }

    @Override
    public PaymentTransactionVO getTransaction(Long payerUserId, String tradeNo) {
        PaymentTransaction transaction = requireTransaction(payerUserId, tradeNo);
        if (transaction.getChannelProfileId() != null && !"mock".equals(transaction.getPaymentEnvironment())) {
            reconcilePayment(tradeNo);
            transaction = requireTransaction(payerUserId, tradeNo);
        }
        return toVo(transaction);
    }

    /** 供通知及定时补偿调用；只信任主动查单的渠道事实，客户端不能提交成功参数。 */
    @Override
    public void reconcilePayment(String tradeNo) {
        PaymentTransaction transaction = transactionMapper.selectOne(new LambdaQueryWrapper<PaymentTransaction>()
            .eq(PaymentTransaction::getTradeNo, tradeNo).last("LIMIT 1"));
        if (transaction == null || transaction.getChannelProfileId() == null || "mock".equals(transaction.getPaymentEnvironment())) return;
        if (REFUNDING.equals(transaction.getStatus()) || REFUNDED.equals(transaction.getStatus())) return;
        if (!PAID.equals(transaction.getStatus())) applyChannelFact(transaction.getId(), moneyExecution.query(transaction.getId()));
        settleRecordedPayment(transaction.getId());
    }

    private void applyChannelFact(Long id, MoneyChannel.PaymentResult result) {
        applyChannelFact(id, result, true);
    }

    private void applyChannelFact(Long id, MoneyChannel.PaymentResult result, boolean settleBusiness) {
        inTransaction(() -> {
            PaymentTransaction transaction = transactionMapper.selectById(id);
            if (transaction == null || !Objects.equals(transaction.getTradeNo(), result.tradeNo())) throw new ChannelUncertainException();
            if (result.state() == MoneyChannel.PaymentState.CLOSED) {
                transactionMapper.update(null, new LambdaUpdateWrapper<PaymentTransaction>()
                    .eq(PaymentTransaction::getId, id).eq(PaymentTransaction::getStatus, PENDING)
                    .set(PaymentTransaction::getStatus, CLOSED));
            } else if (result.state() == MoneyChannel.PaymentState.PAID) {
                if (result.amountCents() != transaction.getAmountCents() || result.channelTradeNo() == null) throw new ChannelUncertainException();
                if (transaction.getChannelTradeNo() != null && !transaction.getChannelTradeNo().equals(result.channelTradeNo())) throw new ChannelUncertainException();
                transactionMapper.update(null, new LambdaUpdateWrapper<PaymentTransaction>()
                    .eq(PaymentTransaction::getId, id).in(PaymentTransaction::getStatus, PENDING, CLOSED)
                    .set(PaymentTransaction::getStatus, PAID).set(PaymentTransaction::getChannelTradeNo, result.channelTradeNo())
                    .set(PaymentTransaction::getPaidTime, result.paidAt() == null ? LocalDateTime.now() : result.paidAt())
                    .set(PaymentTransaction::getChannelLaunchPayload, null));
            }
            return null;
        });
        if (settleBusiness && result.state() == MoneyChannel.PaymentState.PAID) settleRecordedPayment(id);
    }

    /** 先保留真实资金事实，再推进业务；业务暂时冲突不会让已收款记录消失。 */
    private void settleRecordedPayment(Long id) {
        inTransaction(() -> {
            PaymentTransaction candidate = transactionMapper.selectById(id);
            if (candidate == null || !PAID.equals(candidate.getStatus()) || Boolean.TRUE.equals(candidate.getBusinessSettled())) return null;
            PaymentBizType type = PaymentBizType.fromCode(candidate.getBizType());
            // 与购车取消流程保持相同加锁顺序：业务订单先于支付流水。
            CarOrder car = null;
            if (type == PaymentBizType.CAR_DEPOSIT || type == PaymentBizType.CAR_FINAL_PAYMENT || type == PaymentBizType.CAR_ORDER) {
                car = carOrderMapper.selectByIdForUpdate(candidate.getBizId());
            }
            PaymentTransaction transaction = transactionMapper.selectOne(new LambdaQueryWrapper<PaymentTransaction>()
                .eq(PaymentTransaction::getId, id).last("FOR UPDATE"));
            if (!PAID.equals(transaction.getStatus()) || Boolean.TRUE.equals(transaction.getBusinessSettled())) return null;
            if (car != null && CarOrderStatus.CANCELED.equals(car.getOrderStatus())) {
                queueRealRefund(transaction, "订单已取消后的迟到支付自动退款", true);
                return null;
            }
            markPaid(transaction, type, transaction.getBizId(), transaction.getAmountCents(), transaction.getPaidTime());
            if (transactionMapper.update(null, new LambdaUpdateWrapper<PaymentTransaction>()
                .eq(PaymentTransaction::getId, id).eq(PaymentTransaction::getStatus, PAID)
                .set(PaymentTransaction::getBusinessSettled, true)) != 1) throw new ServiceException("支付结算状态已变化");
            return null;
        });
    }

    private PaymentRefund queueRealRefund(PaymentTransaction transaction, String reason, boolean late) {
        Long cancellationId=null;
        if(late && carCancellations!=null && isCarPayment(PaymentBizType.fromCode(transaction.getBizType()))) {
            var record=carCancellations.selectByOrderForUpdate(transaction.getBizId());
            if(record!=null) cancellationId=record.getId();
        }
        return queueRealRefund(transaction,reason,late,cancellationId);
    }

    private PaymentRefund queueRealRefund(PaymentTransaction transaction,String reason,boolean late,Long cancellationId) {
        // 所有购车退款排队入口共用交付限制，包括迟到支付的补偿路径。
        assertRefundable(PaymentBizType.fromCode(transaction.getBizType()),transaction.getBizId());
        if (transactionMapper.update(null, new LambdaUpdateWrapper<PaymentTransaction>()
            .eq(PaymentTransaction::getId, transaction.getId()).eq(PaymentTransaction::getStatus, PAID)
            .set(PaymentTransaction::getStatus, REFUNDING)) != 1) throw new ServiceException("退款申请状态已变化");
        refundPayoutInterlock.assertRefundAllowed(transaction.getId());
        PaymentRefund refund = new PaymentRefund();
        refund.setTransactionId(transaction.getId());
        refund.setRefundNo(nextNo("PR"));
        refund.setAmountCents(transaction.getAmountCents());
        refund.setReason(reason);
        refund.setStatus("PROCESSING");
        refund.setLatePayment(late);
        refund.setCancellationId(cancellationId);
        if (refundMapper.insert(refund) != 1) throw new ServiceException("创建退款流水失败");
        if(cancellationId!=null) refreshCarCancellation(transaction.getBizId());
        return refund;
    }

    @Override
    @Transactional(propagation=Propagation.MANDATORY,rollbackFor=Exception.class)
    public PaymentRefund queueCarCancellationRefund(Long cancellationId,Long paymentId,String reason) {
        var candidate=require(transactionMapper.selectById(paymentId),"原支付交易不存在");
        var type=PaymentBizType.fromCode(candidate.getBizType());
        if(!isCarPayment(type)) throw new ServiceException("取消退款仅适用于购车支付");
        var order=require(carOrderMapper.selectByIdForUpdate(candidate.getBizId()),"购车订单不存在");
        var cancellation=carCancellations.selectByOrderForUpdate(order.getId());
        if(cancellation==null || !Objects.equals(cancellationId,cancellation.getId())
            || !CarOrderStatus.CANCELED.equals(order.getOrderStatus()) || order.getDeliveredTime()!=null) throw new ServiceException("订单尚未授权取消退款");
        var transaction=require(transactionMapper.selectByIdForUpdate(paymentId),"原支付交易不存在");
        if(!PAID.equals(transaction.getStatus()) || transaction.getAmountCents()==null
            || transaction.getAmountCents()<=0 || transaction.getPaidTime()==null) throw new ServiceException("原支付状态不能退款");
        if (transaction.getChannelProfileId() == null) throw new ServiceException("原支付缺少统一渠道配置快照，需后台复核");
        moneyRouter.requireSnapshot(transaction);
        if (!"mock".equals(transaction.getPaymentEnvironment())) {
            return queueRealRefund(transaction,reason,false,cancellationId);
        }
        var refund=queueRealRefund(transaction,reason,false,cancellationId);
        // 显式 Mock 不调用资金网络；使用相同原单与本地核销步骤，不能伪造生产退款。
        LocalDateTime time=LocalDateTime.now();
        if(refundMapper.update(null,new LambdaUpdateWrapper<PaymentRefund>().eq(PaymentRefund::getId,refund.getId())
            .eq(PaymentRefund::getStatus,"PROCESSING").set(PaymentRefund::getStatus,"SUCCESS"))!=1
            || transactionMapper.update(null,new LambdaUpdateWrapper<PaymentTransaction>().eq(PaymentTransaction::getId,paymentId)
            .eq(PaymentTransaction::getStatus,REFUNDING).set(PaymentTransaction::getStatus,REFUNDED)
            .set(PaymentTransaction::getRefundedTime,time))!=1) throw new ServiceException("模拟取消退款核销失败");
        refund.setStatus("SUCCESS");
        outboxService.appendPaymentRefunded(type,transaction.getBizId(),paymentId,transaction.getTradeNo(),refund.getRefundNo(),
            refund.getAmountCents(),time,transaction.getPaidTime());
        refreshCarCancellation(order.getId());
        return refund;
    }

    @Override
    @Transactional(propagation=Propagation.MANDATORY,rollbackFor=Exception.class)
    public void refreshCarCancellation(Long orderId) {
        if(carCancellations==null) return; // 旧专项替身没有取消记录；生产由 Spring 强制注入 Mapper。
        require(carOrderMapper.selectByIdForUpdate(orderId),"购车订单不存在");
        var record=carCancellations.selectByOrderForUpdate(orderId);
        if(record==null) return;
        var payments=new HashMap<Long,PaymentTransaction>();
        for(var payment:transactionMapper.selectCarPaymentsForUpdate(orderId)) payments.put(payment.getId(),payment);
        long total=0,completed=0; boolean failed=false,allCompleted=true;
        for(var refund:refundMapper.selectByCancellationForUpdate(record.getId())) {
            var payment=payments.get(refund.getTransactionId());
            if(payment==null || !Objects.equals(refund.getAmountCents(),payment.getAmountCents()) || refund.getAmountCents()==null
                || refund.getAmountCents()<=0) throw new ServiceException("取消退款关联或金额不一致，需财务复核");
            total=Math.addExact(total,refund.getAmountCents());
            boolean settled="SUCCESS".equals(refund.getStatus()) && REFUNDED.equals(payment.getStatus());
            if(settled) completed=Math.addExact(completed,refund.getAmountCents()); else allCompleted=false;
            if("FAILED".equals(refund.getStatus())) failed=true;
        }
        total=Math.max(total,record.getInitialAmountCents());
        String status=failed?"NEEDS_REVIEW":allCompleted && completed==total?"SUCCESS":"PROCESSING";
        if(carCancellations.update(null,new LambdaUpdateWrapper<CarOrderCancellation>().eq(CarOrderCancellation::getId,record.getId())
            .set(CarOrderCancellation::getTotalAmountCents,total).set(CarOrderCancellation::getRefundedAmountCents,completed)
            .set(CarOrderCancellation::getRefundStatus,status).set(CarOrderCancellation::getUpdateTime,LocalDateTime.now()))!=1) throw new ServiceException("取消退款进度更新失败");
        if(!Objects.equals(status,record.getRefundStatus())) com.ruoyi.server.service.MoneyCarRefundNotificationService
            .appendCancellationProgress(outboxService,carCancellations.selectByOrderForUpdate(orderId),status);
    }

    @Override
    public void reconcileRefund(Long refundId) {
        MoneyChannel.RefundResult result = refundExecution.execute(refundId);
        // 渠道退款成功的事实独立提交，业务回滚冲突时仍保留可恢复的真实资金结果。
        if (result.state() == MoneyChannel.RefundState.SUCCESS) {
            inTransaction(() -> {
                refundMapper.update(null, new LambdaUpdateWrapper<PaymentRefund>()
                    .eq(PaymentRefund::getId, refundId).eq(PaymentRefund::getStatus, "PROCESSING")
                    .set(PaymentRefund::getStatus, "SUCCESS").set(PaymentRefund::getChannelRefundNo, result.channelRefundNo()));
                return null;
            });
            inTransaction(() -> {
                PaymentRefund refund = refundMapper.selectById(refundId);
                PaymentTransaction candidate = transactionMapper.selectById(refund.getTransactionId());
                PaymentBizType type = PaymentBizType.fromCode(candidate.getBizType());
                if (type == PaymentBizType.CAR_DEPOSIT || type == PaymentBizType.CAR_ORDER || type == PaymentBizType.CAR_FINAL_PAYMENT) {
                    carOrderMapper.selectByIdForUpdate(candidate.getBizId());
                }
                PaymentTransaction transaction = transactionMapper.selectOne(new LambdaQueryWrapper<PaymentTransaction>()
                    .eq(PaymentTransaction::getId, candidate.getId()).last("FOR UPDATE"));
                if (REFUNDED.equals(transaction.getStatus())) return null;
                if (!REFUNDING.equals(transaction.getStatus())) throw new ServiceException("原交易退款状态不一致");
                if (!Boolean.TRUE.equals(refund.getLatePayment())) rollbackPaid(type, transaction.getBizId());
                LocalDateTime time = LocalDateTime.now();
                if (transactionMapper.update(null, new LambdaUpdateWrapper<PaymentTransaction>()
                    .eq(PaymentTransaction::getId, transaction.getId()).eq(PaymentTransaction::getStatus, REFUNDING)
                    .set(PaymentTransaction::getStatus, REFUNDED).set(PaymentTransaction::getRefundedTime, time)) != 1) {
                    throw new ServiceException("退款结算状态已变化");
                }
                outboxService.appendPaymentRefunded(type, transaction.getBizId(), transaction.getId(), transaction.getTradeNo(),
                    refund.getRefundNo(), refund.getAmountCents(), time, transaction.getPaidTime());
                if(isCarPayment(type)) refreshCarCancellation(transaction.getBizId());
                return null;
            });
        } else if (result.state() == MoneyChannel.RefundState.FAILED) {
            // 最终失败保留财务冲正锁定，交给后台明确处置，不自动重新生成退款或恢复可提收益。
            inTransaction(()->{
                var refund=refundMapper.selectById(refundId);
                var payment=transactionMapper.selectById(refund.getTransactionId());
                if(isCarPayment(PaymentBizType.fromCode(payment.getBizType()))) carOrderMapper.selectByIdForUpdate(payment.getBizId());
                refundMapper.update(null, new LambdaUpdateWrapper<PaymentRefund>().eq(PaymentRefund::getId, refundId)
                    .eq(PaymentRefund::getStatus, "PROCESSING").set(PaymentRefund::getStatus, "FAILED"));
                if(isCarPayment(PaymentBizType.fromCode(payment.getBizType()))) refreshCarCancellation(payment.getBizId());
                return null;
            });
        }
    }

    private <T> T inTransaction(java.util.function.Supplier<T> work) {
        if (transactionManager == null) return work.get();
        return new TransactionTemplate(transactionManager).execute(status -> work.get());
    }

    /**
     * 最终应付额为零时不调用支付渠道，也不创建伪支付流水；通过订单 CAS 与 Outbox 事件
     * 留下可审计的零金额结算事实，避免交付状态机永久等待。
     */
    private PaymentTransactionVO settleZeroAmount(PaymentTransaction transaction, PaymentBizType bizType) {
        LocalDateTime settledTime = LocalDateTime.now();
        transaction.setStatus(PAID);
        transaction.setBusinessSettled(true);
        transaction.setPaidTime(settledTime);
        transaction.setRequestPayload("{\"settlementMode\":\"ZERO_AMOUNT\"}");
        transaction.setResponsePayload("{\"tradeState\":\"SUCCESS\",\"settlementMode\":\"ZERO_AMOUNT\"}");
        // 零金额结算只记录订单状态和 Outbox 审计事实，不写入伪造的渠道支付流水。
        markPaid(transaction, bizType, transaction.getBizId(), transaction.getAmountCents(), settledTime);
        return toVo(transaction);
    }

    @Override
    public Map<String, Object> quote(Long payerUserId, String bizType, Long bizId) {
        PaymentBizType type = PaymentBizType.fromCode(bizType);
        Target target = resolveTarget(payerUserId, type, bizId);
        return Map.of("bizType", type.getCode(), "bizId", bizId, "bizNo", target.bizNo(),
            "amountCents", target.amountCents(), "zeroAmountSettlement", target.zeroAmountSettlement());
    }

    @Override
    public PaymentTransactionVO getLatest(Long payerUserId, String bizType, Long bizId) {
        PaymentBizType type = PaymentBizType.fromCode(bizType);
        PaymentTransaction transaction = latest(type, bizId);
        if (transaction == null) resolveTarget(payerUserId, type, bizId);
        else assertOwner(payerUserId, transaction.getPayerUserId());
        return transaction == null ? null : toVo(transaction);
    }

    /**
     * 金额调整必须先关闭仍可支付的渠道交易，再释放本地待支付唯一键。渠道关闭失败或本地
     * 状态已经被支付回调抢占时均抛出异常，调用方的订单金额更新会随事务回滚。
     */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void closePendingPayment(PaymentBizType bizType, Long bizId, String reason) {
        closePendingPaymentInternal(bizType, bizId, reason);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void closePendingPaymentInTransaction(PaymentBizType bizType, Long bizId, String reason) {
        closePendingPaymentInternal(bizType, bizId, reason);
    }

    /**
     * 关闭渠道交易后必须提交本地 CLOSED 状态，即使调用方后续的订单更新因并发失败回滚。
     * 否则渠道已不可支付而本地流水仍为 PENDING，后续请求会反复拿到失效旧流水。
     */
    private void closePendingPaymentInNewTransaction(PaymentBizType bizType, Long bizId, String reason) {
        if (transactionManager == null) {
            // 纯单元测试未启动 Spring 事务时仍执行同一业务逻辑。
            closePendingPaymentInternal(bizType, bizId, reason);
            return;
        }
        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
            closePendingPaymentInternal(bizType, bizId, reason));
    }

    private void closePendingPaymentInternal(PaymentBizType bizType, Long bizId, String reason) {
        PaymentTransaction current = latest(bizType, bizId);
        if (current != null && PENDING.equals(current.getStatus()) && current.getChannelProfileId() != null
            && !"mock".equals(current.getPaymentEnvironment())) {
            // 关单是可重复的渠道操作。独立保存关单事实，即使后面的业务修改回滚也不能把渠道“重新打开”。
            // 此时调用方可能持有业务订单锁，故这里只记录资金事实，业务结算交给释放订单锁后的补偿任务。
            TransactionTemplate outside = new TransactionTemplate(transactionManager);
            outside.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_NOT_SUPPORTED);
            outside.executeWithoutResult(status -> {
                MoneyChannel.PaymentResult result = moneyExecution.close(current.getId());
                applyChannelFact(current.getId(), result, false);
                if (result.state() != MoneyChannel.PaymentState.CLOSED) throw new ServiceException("原交易已经支付，请刷新订单后处理");
            });
            return;
        }
        PaymentTransaction pending = latestPending(bizType, bizId);
        if (pending == null) {
            return;
        }
        String normalizedReason = reason == null ? "BUSINESS_AMOUNT_CHANGED"
            : reason.replace("\\", "\\\\").replace("\"", "\\\"").replace("\r", "").replace("\n", "");
        int closed = transactionMapper.update(null, new LambdaUpdateWrapper<PaymentTransaction>()
            .eq(PaymentTransaction::getId, pending.getId())
            .eq(PaymentTransaction::getStatus, PENDING)
            .set(PaymentTransaction::getStatus, CLOSED)
            .set(PaymentTransaction::getResponsePayload,
                "{\"tradeState\":\"CLOSED\",\"reason\":\"" + normalizedReason + "\"}"));
        if (closed != 1) {
            throw new ServiceException("待支付交易状态已变化，不能调整订单金额");
        }
    }

    @Override
    public boolean hasSuccessfulPayment(PaymentBizType bizType, Long bizId) {
        return transactionMapper.selectCount(new LambdaQueryWrapper<PaymentTransaction>()
            .eq(PaymentTransaction::getBizType, bizType.getCode())
            .eq(PaymentTransaction::getBizId, bizId)
            .in(PaymentTransaction::getStatus, PAID, REFUNDING, REFUNDED)) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmMock(Long payerUserId, String tradeNo) {
        PaymentTransaction transaction = requireTransaction(payerUserId, tradeNo);
        if (PAID.equals(transaction.getStatus()) || REFUNDED.equals(transaction.getStatus())) return;
        if (CLOSED.equals(transaction.getStatus())
            && PaymentBizType.CAR_DEPOSIT.getCode().equals(transaction.getBizType())) {
            handleLateReleasedDepositPayment(transaction);
            return;
        }
        if (!PENDING.equals(transaction.getStatus())) throw new ServiceException("当前交易不能确认支付成功");
        if (!"mock".equals(transaction.getPaymentEnvironment())) {
            throw new ServiceException("仅 Mock 交易可模拟支付成功");
        }
        moneyRouter.requireSnapshot(transaction);
        // 购车定金支付与订单取消/释放统一先锁订单，再锁支付流水，避免互相等待。
        if (PaymentBizType.CAR_DEPOSIT.getCode().equals(transaction.getBizType())) {
            CarOrder lockedOrder = carOrderMapper.selectByIdForUpdate(transaction.getBizId());
            if (lockedOrder == null) {
                throw new ServiceException("购车订单不存在");
            }
            // 兼容上线前已经取消但仍遗留 PENDING 的支付单：先收口为 CLOSED，
            // 再复用迟到支付退款流程，不允许回调重新打开订单或绑定车辆。
            if (CarOrderStatus.CANCELED.equals(lockedOrder.getOrderStatus())) {
                if (transactionMapper.update(null, new LambdaUpdateWrapper<PaymentTransaction>()
                    .eq(PaymentTransaction::getId, transaction.getId())
                    .eq(PaymentTransaction::getStatus, PENDING)
                    .set(PaymentTransaction::getStatus, CLOSED)
                    .set(PaymentTransaction::getResponsePayload,
                        "{\"tradeState\":\"CLOSED\",\"lateCanceledOrder\":true}")) != 1) {
                    throw new ServiceException("支付交易状态已变化，请刷新后重试");
                }
                transaction.setStatus(CLOSED);
                handleLateReleasedDepositPayment(transaction);
                return;
            }
        }
        LocalDateTime paidTime = LocalDateTime.now();
        if (transactionMapper.update(null, new LambdaUpdateWrapper<PaymentTransaction>()
            .eq(PaymentTransaction::getId, transaction.getId()).eq(PaymentTransaction::getStatus, PENDING)
            .set(PaymentTransaction::getStatus, PAID).set(PaymentTransaction::getPaidTime, paidTime)
            .set(PaymentTransaction::getBusinessSettled, true)
            .set(PaymentTransaction::getResponsePayload, "{\"tradeState\":\"SUCCESS\"}")) != 1) {
            throw new ServiceException("支付交易状态已变化，请刷新后重试");
        }
        markPaid(transaction, PaymentBizType.fromCode(transaction.getBizType()), transaction.getBizId(),
            transaction.getAmountCents(), paidTime);
    }

    /**
     * 本地关闭支付单不等于支付渠道一定没有扣款。Mock 回调若在后台释放后迟到达，只记录资金
     * 成功并立即退款，绝不再次预占或推进已经取消的订单。真实渠道回调接入时必须复用此语义。
     */
    private void handleLateReleasedDepositPayment(PaymentTransaction transaction) {
        if (!"mock".equals(transaction.getPaymentEnvironment())) {
            throw new ServiceException("真实支付迟到回调须由已接入的退款通道处理");
        }
        CarOrder order = carOrderMapper.selectByIdForUpdate(transaction.getBizId());
        if (order == null || !CarOrderStatus.CANCELED.equals(order.getOrderStatus())) {
            throw new ServiceException("已关闭支付交易不能确认支付成功");
        }
        LocalDateTime paidTime = LocalDateTime.now();
        if (transactionMapper.update(null, new LambdaUpdateWrapper<PaymentTransaction>()
            .eq(PaymentTransaction::getId, transaction.getId())
            .eq(PaymentTransaction::getStatus, CLOSED)
            .set(PaymentTransaction::getStatus, PAID)
            .set(PaymentTransaction::getPaidTime, paidTime)
            .set(PaymentTransaction::getResponsePayload,
                "{\"tradeState\":\"SUCCESS\",\"lateAfterVehicleRelease\":true}")) != 1) {
            throw new ServiceException("支付交易状态已变化，请刷新后重试");
        }
        transaction.setStatus(PAID);
        transaction.setPaidTime(paidTime);

        if(carCancellations!=null) {
            var cancellation=carCancellations.selectByOrderForUpdate(transaction.getBizId());
            if(cancellation!=null) {
                var lateRefund=queueCarCancellationRefund(cancellation.getId(),transaction.getId(),"取消订单后的迟到模拟定金自动退款");
                if(refundMapper.update(null,new LambdaUpdateWrapper<PaymentRefund>().eq(PaymentRefund::getId,lateRefund.getId())
                    .set(PaymentRefund::getLatePayment,true))!=1) throw new ServiceException("迟到退款标记保存失败");
                return;
            }
        }

        if (transactionMapper.update(null, new LambdaUpdateWrapper<PaymentTransaction>()
            .eq(PaymentTransaction::getId, transaction.getId())
            .eq(PaymentTransaction::getStatus, PAID)
            .set(PaymentTransaction::getStatus, REFUNDING)) != 1) {
            throw new ServiceException("迟到定金退款状态已变化，请刷新后重试");
        }
        refundPayoutInterlock.assertRefundAllowed(transaction.getId());
        PaymentRefund refund = new PaymentRefund();
        refund.setTransactionId(transaction.getId());
        refund.setRefundNo(nextNo("PR"));
        refund.setAmountCents(transaction.getAmountCents());
        refund.setReason("支付成功但车辆预占已释放，自动退款");
        refund.setStatus("PROCESSING");
        if (refundMapper.insert(refund) != 1) throw new ServiceException("创建迟到定金退款流水失败");
        LocalDateTime refundedTime = LocalDateTime.now();
        refund.setStatus("SUCCESS");
        if (refundMapper.updateById(refund) != 1 || transactionMapper.update(null,
            new LambdaUpdateWrapper<PaymentTransaction>()
                .eq(PaymentTransaction::getId, transaction.getId())
                .eq(PaymentTransaction::getStatus, REFUNDING)
                .set(PaymentTransaction::getStatus, REFUNDED)
                .set(PaymentTransaction::getRefundedTime, refundedTime)) != 1) {
            throw new ServiceException("更新迟到定金退款结果失败");
        }
        outboxService.append("car_order", transaction.getBizId(), "CAR_DEPOSIT_LATE_PAYMENT_REFUNDED",
            "CAR_DEPOSIT_LATE_PAYMENT_REFUNDED:" + transaction.getId(),
            Map.of("orderId", transaction.getBizId(), "tradeNo", transaction.getTradeNo(),
                "refundNo", refund.getRefundNo(), "reason", refund.getReason()));
        outboxService.appendPaymentRefunded(PaymentBizType.CAR_DEPOSIT, transaction.getBizId(),
            transaction.getId(), transaction.getTradeNo(), refund.getRefundNo(), transaction.getAmountCents(),
            refundedTime, paidTime);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refund(Long payerUserId, String tradeNo, PaymentRefundDTO dto) {
        PaymentTransaction transaction = requireTransaction(payerUserId, tradeNo);
        PaymentBizType refundType = PaymentBizType.fromCode(transaction.getBizType());
        assertRefundable(refundType, transaction.getBizId());
        if (isCarPayment(refundType)) {
            // 先锁订单，再锁流水；锁等待结束后不能继续使用付款人查询阶段的旧状态。
            transaction = require(transactionMapper.selectByIdForUpdate(transaction.getId()), "支付交易不存在");
            if (!Objects.equals(payerUserId, transaction.getPayerUserId())
                || !Objects.equals(tradeNo, transaction.getTradeNo())) throw new ServiceException("无权退款该支付交易");
        }
        if (transaction.getChannelProfileId() == null) throw new ServiceException("原支付缺少统一渠道配置快照，需后台复核");
        moneyRouter.requireSnapshot(transaction);
        if (!"mock".equals(transaction.getPaymentEnvironment())) {
            if (REFUNDING.equals(transaction.getStatus()) || REFUNDED.equals(transaction.getStatus())) return;
            if (!PAID.equals(transaction.getStatus()) || !Boolean.TRUE.equals(transaction.getBusinessSettled())) {
                throw new ServiceException("支付尚未完成业务结算，请稍后重试");
            }
            if (!Objects.equals(transaction.getAmountCents(), dto.getAmountCents())) throw new ServiceException("当前仅支持整单退款");
            PaymentBizType type = PaymentBizType.fromCode(transaction.getBizType());
            prepareAfterSaleCommissionRefund(type, transaction.getBizId());
            queueRealRefund(transaction, dto.getReason().trim(), false);
            return;
        }
        if (!PAID.equals(transaction.getStatus())) throw new ServiceException("仅已支付交易可以退款");
        if (!"mock".equals(transaction.getPaymentEnvironment())) throw new ServiceException("支付渠道环境无效");
        if (!Objects.equals(transaction.getAmountCents(), dto.getAmountCents())) {
            throw new ServiceException("当前仅支持整单退款，退款金额必须与实际支付金额一致");
        }
        /*
         * 渠道退款属于不可由数据库事务回滚的外部副作用。业务可退款校验完成后，先用状态 CAS
         * 抢占本次退款并持有交易行锁，再调用渠道；否则两个并发请求会先各自调用一次渠道，
         * 直到第二个请求更新交易状态时才发现冲突，形成重复退款。
         */
        if (transactionMapper.update(null, new LambdaUpdateWrapper<PaymentTransaction>()
            .eq(PaymentTransaction::getId, transaction.getId()).eq(PaymentTransaction::getStatus, PAID)
            .set(PaymentTransaction::getStatus, REFUNDING)) != 1) throw new ServiceException("支付交易状态已变化");
        refundPayoutInterlock.assertRefundAllowed(transaction.getId());
        PaymentRefund refund = new PaymentRefund();
        refund.setTransactionId(transaction.getId()); refund.setRefundNo(nextNo("PR"));
        refund.setAmountCents(dto.getAmountCents()); refund.setReason(dto.getReason().trim()); refund.setStatus("PROCESSING");
        if (refundMapper.insert(refund) != 1) throw new ServiceException("创建退款流水失败");
        /* Mock 渠道没有外部资金副作用；先落退款流水，确保后续模拟动作失败时整笔事务一起回滚。 */
        prepareAfterSaleCommissionRefund(PaymentBizType.fromCode(transaction.getBizType()), transaction.getBizId());
        rollbackPaid(PaymentBizType.fromCode(transaction.getBizType()), transaction.getBizId());
        LocalDateTime refundedTime = LocalDateTime.now();
        refund.setStatus("SUCCESS");
        if (refundMapper.updateById(refund) != 1 || transactionMapper.update(null, new LambdaUpdateWrapper<PaymentTransaction>()
            .eq(PaymentTransaction::getId, transaction.getId()).eq(PaymentTransaction::getStatus, REFUNDING)
            .set(PaymentTransaction::getStatus, REFUNDED).set(PaymentTransaction::getRefundedTime, refundedTime)) != 1) {
            throw new ServiceException("更新退款结果失败");
        }
        PaymentBizType refundedType = PaymentBizType.fromCode(transaction.getBizType());
        outboxService.appendPaymentRefunded(refundedType, transaction.getBizId(), transaction.getId(),
            transaction.getTradeNo(), refund.getRefundNo(), transaction.getAmountCents(), refundedTime,
            transaction.getPaidTime());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refundCarDepositForOrder(Long orderId, String reason) {
        // 后台释放实车也必须参加交付互锁，不能从定金入口绕过已交付限制。
        assertRefundable(PaymentBizType.CAR_DEPOSIT, orderId);
        PaymentTransaction transaction = transactionMapper.selectOne(new LambdaQueryWrapper<PaymentTransaction>()
            .eq(PaymentTransaction::getBizType, PaymentBizType.CAR_DEPOSIT.getCode())
            .eq(PaymentTransaction::getBizId, orderId)
            .eq(PaymentTransaction::getStatus, PAID)
            .orderByDesc(PaymentTransaction::getId)
            .last("LIMIT 1 FOR UPDATE"), false);
        if (transaction == null) throw new ServiceException("订单没有可退款的定金支付流水");
        if (transaction.getChannelProfileId() == null) throw new ServiceException("原支付缺少统一渠道配置快照，需后台复核");
        moneyRouter.requireSnapshot(transaction);
        if (!"mock".equals(transaction.getPaymentEnvironment())) {
            queueRealRefund(transaction, reason == null || reason.isBlank() ? "后台释放车辆" : reason.trim(), false);
            return;
        }
        if (transactionMapper.update(null, new LambdaUpdateWrapper<PaymentTransaction>()
            .eq(PaymentTransaction::getId, transaction.getId())
            .eq(PaymentTransaction::getStatus, PAID)
            .set(PaymentTransaction::getStatus, REFUNDING)) != 1) {
            throw new ServiceException("定金退款状态已变化，请刷新后重试");
        }
        refundPayoutInterlock.assertRefundAllowed(transaction.getId());
        PaymentRefund refund = new PaymentRefund();
        refund.setTransactionId(transaction.getId());
        refund.setRefundNo(nextNo("PR"));
        refund.setAmountCents(transaction.getAmountCents());
        refund.setReason(reason == null || reason.isBlank() ? "后台释放车辆" : reason.trim());
        refund.setStatus("PROCESSING");
        if (refundMapper.insert(refund) != 1) throw new ServiceException("创建定金退款流水失败");
        rollbackPaid(PaymentBizType.CAR_DEPOSIT, orderId);
        LocalDateTime refundedTime = LocalDateTime.now();
        refund.setStatus("SUCCESS");
        if (refundMapper.updateById(refund) != 1 || transactionMapper.update(null,
            new LambdaUpdateWrapper<PaymentTransaction>()
                .eq(PaymentTransaction::getId, transaction.getId())
                .eq(PaymentTransaction::getStatus, REFUNDING)
                .set(PaymentTransaction::getStatus, REFUNDED)
                .set(PaymentTransaction::getRefundedTime, refundedTime)) != 1) {
            throw new ServiceException("更新定金退款结果失败");
        }
        outboxService.appendPaymentRefunded(PaymentBizType.CAR_DEPOSIT, orderId,
            transaction.getId(), transaction.getTradeNo(), refund.getRefundNo(),
            transaction.getAmountCents(), refundedTime, transaction.getPaidTime());
    }

    private Target resolveTarget(Long payerUserId, PaymentBizType type, Long id) {
        if (payerUserId == null) throw new ServiceException("请先登录后再支付");
        return switch (type) {
            case CAR_ORDER -> carTarget(payerUserId, id);
            case CAR_DEPOSIT -> carDepositTarget(payerUserId, id);
            case CAR_FINAL_PAYMENT -> carFinalPaymentTarget(payerUserId, id);
            // 月供直接进入贷款银行账户；平台只保留历史交易回调兼容，不再创建新的月供支付单。
            case CAR_REPAYMENT -> throw new ServiceException("月供请按贷款银行约定方式还款，APP不收取月供");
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
        if(CarOrderStatus.CANCELED.equals(order.getOrderStatus()) || order.getDeliveredTime()!=null) throw new ServiceException("当前购车订单不可支付");
        if (order.getDepositAmountCents() != null
            || (java.util.List.of("new_car", "used_car").contains(order.getOrderType())
                && order.getPurchaseStage() != null && !order.getPurchaseStage().isBlank())) {
            throw new ServiceException("当前购车订单须按定金和尾款流程支付");
        }
        long amount = order.getTotalAmount() == null ? 0L : order.getTotalAmount();
        if (PaymentType.LOAN.equals(order.getPaymentType())) {
            CarOrderInfo info = require(carOrderInfoMapper.selectById(id), "购车订单缺少价格快照");
            amount = info.getUpfrontPaymentCents() != null
                ? info.getUpfrontPaymentCents() : value(info.getDownPaymentCents());
        }
        return target(order.getOrderNo(), amount);
    }

    /**
     * 支付流水落库后再次读取订单当前版本，防止后台调整定金与支付创建跨事务交错时把旧金额送入渠道。
     * 使用 FOR UPDATE 与订单更新的行锁形成同一锁顺序：支付流水行 -> 订单行；后台调整在关闭流水后更新订单。
     */
    private void assertDepositTransactionSnapshot(Long orderId, PaymentTransaction transaction) {
        CarOrder current = carOrderMapper.selectOne(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getId, orderId)
            .last("LIMIT 1 FOR UPDATE"), false);
        if (current == null || !Objects.equals(current.getDepositAmountCents(), transaction.getAmountCents())
            || !"wait_deposit".equals(current.getPurchaseStage())
            || current.getDepositPaidTime() != null || current.getDeliveredTime() != null
            || CarOrderStatus.CANCELED.equals(current.getOrderStatus())) {
            int closed = transactionMapper.update(null, new LambdaUpdateWrapper<PaymentTransaction>()
                .eq(PaymentTransaction::getId, transaction.getId())
                .eq(PaymentTransaction::getStatus, PENDING)
                .set(PaymentTransaction::getStatus, CLOSED)
                .set(PaymentTransaction::getResponsePayload,
                    "{\"tradeState\":\"CLOSED\",\"reason\":\"DEPOSIT_ORDER_CHANGED\"}"));
            if (closed != 1) {
                throw new ServiceException("支付订单状态已变化，请刷新后重试");
            }
            throw new ServiceException("定金金额或订单阶段已变化，请刷新后重试");
        }
    }

    /**
     * 尾款支付单创建后、调用外部渠道前的最终一致性复核。
     *
     * <p>交易金额来自车主确认后的费用快照。这里锁定订单行后重新读取费用快照；旧费用流程要求
     * 最终费用状态已确认，新合同流程则以完整的已确认签约报价为准。确认依据和剩余应付额都未改变
     * 时才允许继续调用渠道；否则拒绝本次请求，要求调用方刷新后重试。</p>
     */
    private void assertFinalPaymentTransactionSnapshot(Long orderId, PaymentTransaction transaction) {
        CarOrder current = carOrderMapper.selectOne(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getId, orderId).last("LIMIT 1 FOR UPDATE"), false);
        CarOrderInfo info = carOrderInfoMapper.selectById(orderId);
        // 新合同流程以已确认签约报价作为最终费用凭据，不依赖旧流程的费用状态同步。
        boolean confirmedContractQuote = current != null && current.getContractSignedTime() != null
            && PurchaseFeeFinalizationService.hasConfirmedContractQuote(info);
        boolean valid = current != null && info != null
            && (current.getDepositPaidTime() != null
                || PaymentType.FREE_CAR.equals(current.getPaymentType()))
            && current.getContractSignedTime() != null
            && current.getFinalPaymentPaidTime() == null
            && current.getDeliveredTime() == null
            && !CarOrderStatus.CANCELED.equals(current.getOrderStatus())
            && ("wait_final_payment".equals(current.getPurchaseStage()) || confirmedContractQuote)
            && PurchaseFeeFinalizationService.isFinalFeeConfirmed(info);
        long remaining = valid ? Math.max(0L,
            value(info.getUpfrontPaymentCents() == null ? info.getDownPaymentCents() : info.getUpfrontPaymentCents())
                - (PaymentType.FREE_CAR.equals(current.getPaymentType())
                    ? 0L : value(current.getDepositAmountCents()))) : -1L;
        if (!valid || remaining != transaction.getAmountCents()) {
            int closed = transactionMapper.update(null, new LambdaUpdateWrapper<PaymentTransaction>()
                .eq(PaymentTransaction::getId, transaction.getId())
                .eq(PaymentTransaction::getStatus, PENDING)
                .set(PaymentTransaction::getStatus, CLOSED)
                .set(PaymentTransaction::getResponsePayload,
                    "{\"tradeState\":\"CLOSED\",\"reason\":\"FINAL_FEE_SNAPSHOT_CHANGED\"}"));
            if (closed != 1) {
                throw new ServiceException("支付订单状态已变化，请刷新后重试");
            }
            throw new ServiceException("最终费用或支付金额已变化，请刷新后重试");
        }
    }

    private Target carDepositTarget(Long userId, Long id) {
        CarOrder order = require(carOrderMapper.selectById(id), "购车订单不存在");
        assertCarOwner(userId, order);
        if (PaymentType.FREE_CAR.equals(order.getPaymentType())) {
            throw new ServiceException("免费车订单无需支付定金");
        }
        if (CarOrderStatus.CANCELED.equals(order.getOrderStatus()) || order.getDeliveredTime() != null) {
            throw new ServiceException("当前购车订单不可支付定金");
        }
        if (order.getDepositPaidTime() != null) {
            throw new ServiceException("购车定金已经支付，请勿重复支付");
        }
        if (!"wait_deposit".equals(order.getPurchaseStage())) {
            throw new ServiceException("购车定金尚待后台确认或订单阶段已变化");
        }
        Long depositAmountCents = order.getDepositAmountCents();
        if (depositAmountCents == null || depositAmountCents <= 0) {
            throw new ServiceException("购车定金尚待后台确认");
        }
        return target(order.getOrderNo() + "-DEPOSIT", depositAmountCents);
    }

    private Target carFinalPaymentTarget(Long userId, Long id) {
        CarOrder order = require(carOrderMapper.selectById(id), "购车订单不存在");
        assertCarOwner(userId, order);
        if (!PaymentType.FREE_CAR.equals(order.getPaymentType()) && order.getDepositPaidTime() == null) {
            throw new ServiceException("请先完成购车定金支付");
        }
        if (order.getContractSignedTime() == null) {
            throw new ServiceException("购车合同尚未完成全部签署");
        }
        if (order.getFinalPaymentPaidTime() != null) {
            throw new ServiceException("购车尾款或首付差额已经支付");
        }
        finalPaymentReadinessService.assertReadyForFinalPayment(id);
        CarOrderInfo info = require(carOrderInfoMapper.selectById(id), "购车订单缺少价格快照");
        if (PaymentType.LOAN.equals(order.getPaymentType())) {
            String financeStatus = info.getRepaymentStatus();
            if (financeStatus == null || !List.of("approved", "funding_in_progress", "funded", "repaying", "settled")
                .contains(financeStatus)) {
                throw new ServiceException("贷款尚未审批通过，不能支付首付差额");
            }
        }
        long finalUpfrontCents = info.getUpfrontPaymentCents() != null
            ? info.getUpfrontPaymentCents() : value(info.getDownPaymentCents());
        long paidDeposit = PaymentType.FREE_CAR.equals(order.getPaymentType())
            ? 0L : value(order.getDepositAmountCents());
        long remainingCents = Math.max(0L, finalUpfrontCents - paidDeposit);
        return remainingCents == 0L
            ? new Target(order.getOrderNo() + "-FINAL", 0L, true)
            : target(order.getOrderNo() + "-FINAL", remainingCents);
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
    private Target insuranceTarget(Long userId, Long id) {
        CarInsurancePolicy policy = require(insurancePolicyMapper.selectById(id), "保单不存在");
        if (!"renewal".equals(policy.getPolicyKind())) {
            throw new ServiceException("购车初保已包含在购车尾款中，历史保单也不能创建独立支付单");
        }
        if (!"effective".equals(policy.getStatus()) || !"0".equals(policy.getPayStatus())
            || policy.getPremiumCents() == null || policy.getPremiumCents() <= 0) {
            throw new ServiceException("仅已生效且待收款的续保保单可以支付");
        }
        CarOrder order = require(carOrderMapper.selectById(policy.getOrderId()), "关联购车订单不存在");
        if (order.getCancelledTime() != null || CarOrderStatus.CANCELED.equals(order.getOrderStatus())) {
            throw new ServiceException("已取消购车订单的续保保单不能支付");
        }
        assertCarOwner(userId, order);
        return target(policy.getPolicyNo() == null ? "INS" + policy.getId() : policy.getPolicyNo(), policy.getPremiumCents());
    }

    private void markPaid(PaymentTransaction transaction, PaymentBizType type, Long id, Long amountCents,
                          LocalDateTime time) {
        if (type == PaymentBizType.CAR_DEPOSIT && vehicleReservationService != null) {
            vehicleReservationService.promoteReservedToLocked(id, time);
        }
        int rows = switch(type) {
            case CAR_ORDER -> carOrderMapper.update(null,new LambdaUpdateWrapper<CarOrder>().eq(CarOrder::getId,id).isNull(CarOrder::getOrderPaidTime).isNull(CarOrder::getDeliveredTime).ne(CarOrder::getOrderStatus,CarOrderStatus.CANCELED).set(CarOrder::getOrderPaidTime,time).set(CarOrder::getOrderStatus,CarOrderStatus.PROCESSING));
            case CAR_DEPOSIT -> carOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
                .eq(CarOrder::getId, id)
                .isNull(CarOrder::getDepositPaidTime)
                .isNull(CarOrder::getDeliveredTime)
                .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
                // 定金金额和待支付阶段共同构成支付确认的并发裁决点；后台调整后旧流水不能再推进订单。
                .eq(CarOrder::getPurchaseStage, "wait_deposit")
                .eq(CarOrder::getDepositAmountCents, amountCents)
                .set(CarOrder::getDepositPaidTime, time)
                .set(CarOrder::getPurchaseStage, "wait_contract"));
            case CAR_FINAL_PAYMENT -> carOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
                .eq(CarOrder::getId, id)
                .and(wrapper -> wrapper.isNotNull(CarOrder::getDepositPaidTime)
                    .or().eq(CarOrder::getPaymentType, PaymentType.FREE_CAR))
                .isNotNull(CarOrder::getContractSignedTime)
                .isNull(CarOrder::getFinalPaymentPaidTime)
                .isNull(CarOrder::getDeliveredTime)
                .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
                // 旧流程以费用状态和订单阶段为准；新合同流程以完整签约报价为准，避免支付成功后回调仍被旧状态拦截。
                .exists("SELECT 1 FROM car_order_info final_fee WHERE final_fee.order_id = car_order.id "
                    + "AND ((final_fee.contract_fee_flow_version = 2 "
                    + "AND final_fee.contract_fee_status = 'confirmed' "
                    + "AND final_fee.contract_customer_service_fee_cents IS NOT NULL "
                    + "AND final_fee.contract_gps_fee_cents IS NOT NULL "
                    + "AND final_fee.contract_purchase_tax_cents IS NOT NULL "
                    + "AND final_fee.contract_insurance_cents IS NOT NULL "
                    + "AND final_fee.contract_license_fee_cents IS NOT NULL) "
                    + "OR (COALESCE(final_fee.contract_fee_flow_version, 0) <> 2 "
                    + "AND final_fee.fee_adjustment_status = 'confirmed' "
                    + "AND car_order.purchase_stage = 'wait_final_payment')) "
                    + "AND GREATEST(0, COALESCE(final_fee.upfront_payment_cents, final_fee.down_payment_cents) "
                    + "- CASE WHEN car_order.payment_type = 'free_car' THEN 0 "
                    + "ELSE COALESCE(car_order.deposit_amount_cents, 0) END) = " + value(amountCents))
                .set(CarOrder::getFinalPaymentPaidTime, time)
                .set(CarOrder::getOrderPaidTime, time)
                .set(CarOrder::getOrderStatus, CarOrderStatus.PROCESSING)
                // 尾款与配车可并行完成；如果实车已分配，付款后直接进入待交付阶段。
                .set(CarOrder::getPurchaseStage, resolveFinalPaymentStage(id)));
            case CAR_REPAYMENT -> repaymentMapper.update(null,new LambdaUpdateWrapper<CarOrderRepaymentRecord>().eq(CarOrderRepaymentRecord::getId,id).eq(CarOrderRepaymentRecord::getStatus,"unpaid").set(CarOrderRepaymentRecord::getStatus,"paid").set(CarOrderRepaymentRecord::getPaidTime,time));
            case ACCESSORY_ORDER -> markAccessoryPaid(id, time, transaction);
            case CHARGING_ORDER -> chargingOrderMapper.update(null,new LambdaUpdateWrapper<DistChargingOrder>().eq(DistChargingOrder::getId,id).eq(DistChargingOrder::getPayStatus,PayStatus.UNPAID).set(DistChargingOrder::getPayStatus,PayStatus.PAID).set(DistChargingOrder::getPayWay, transaction != null && "alipay".equals(transaction.getPaymentMethod()) ? PayWay.ALIPAY : PayWay.WECHAT).set(DistChargingOrder::getPayTime,time));
            case MAINTENANCE_ORDER -> maintenanceOrderMapper.update(null,new LambdaUpdateWrapper<DistMaintenanceOrder>().eq(DistMaintenanceOrder::getId,id).eq(DistMaintenanceOrder::getPayStatus,"0").set(DistMaintenanceOrder::getPayStatus,"1"));
            case RESCUE_ORDER -> rescueOrderMapper.update(null,new LambdaUpdateWrapper<DistRescueOrder>().eq(DistRescueOrder::getId,id).eq(DistRescueOrder::getPayStatus,"0").set(DistRescueOrder::getPayStatus,"1").set(DistRescueOrder::getPayWay,transaction == null ? "wechat" : transaction.getPaymentMethod()).set(DistRescueOrder::getPaidTime,time));
            case INSURANCE_POLICY -> insurancePolicyMapper.update(null,new LambdaUpdateWrapper<CarInsurancePolicy>().eq(CarInsurancePolicy::getId,id).eq(CarInsurancePolicy::getPayStatus,"0").set(CarInsurancePolicy::getPayStatus,"1").set(CarInsurancePolicy::getPaidTime,time));
        };
        if (rows != 1) {
            throw new ServiceException("业务订单状态已变化，不能确认支付");
        }
        /*
         * 支付事实已经由上面的状态 CAS 在当前事务内落库；分佣、利润草稿等派生动作不能在支付
         * 回调线程扫描全表。以支付类型、业务主键和支付时刻组成稳定事件键，重复回调会在 CAS 前返回，
         * 重放则由 Outbox 幂等键收敛。保险消费者仍会等待保单生效事件才产生佣金。
         */
        // 所有支付类型统一发布 PAYMENT_COMPLETED。购车阶段事件仍保留给订单责任域，
        // 财务消费者对购车 PAYMENT_COMPLETED 只更新实收快照，不重复生成购车台账。
        outboxService.appendPaymentCompleted(type, id,
            transaction == null ? null : transaction.getId(),
            transaction == null ? null : transaction.getTradeNo(), amountCents, time);
        if (type == PaymentBizType.CAR_DEPOSIT || type == PaymentBizType.CAR_FINAL_PAYMENT) {
            String eventType = type == PaymentBizType.CAR_DEPOSIT
                ? BusinessEventTypes.CAR_DEPOSIT_PAID : BusinessEventTypes.CAR_FINAL_PAYMENT_PAID;
            outboxService.append(
                "car_order", id, eventType, eventType + ":" + id,
                Map.of("orderId", id, "bizType", type.getCode(), "paidTime", time.toString()));
            if (type == PaymentBizType.CAR_DEPOSIT) {
                outboxService.append("car_order", id,
                    SalesmanBusinessNotificationService.EVENT_ORDER_DEPOSIT_PAID_NOTIFICATION,
                    SalesmanBusinessNotificationService.EVENT_ORDER_DEPOSIT_PAID_NOTIFICATION + ":" + id + ":" + time,
                    Map.of("orderId", id, "eventVersion", time.toString()));
            }
        }
        // 新购车订单以尾款/首付差额支付作为“订单已付款”事实；历史整单支付同样在此处触发。
        if (type == PaymentBizType.CAR_ORDER || type == PaymentBizType.CAR_FINAL_PAYMENT) {
            // Payment time is the notification version: an identical callback is idempotent, while a later re-payment
            // after a refund becomes a new event and is delivered through the retry/dead-letter pipeline.
            outboxService.append(
                "car_order", id, SalesmanBusinessNotificationService.EVENT_ORDER_PAID_NOTIFICATION,
                SalesmanBusinessNotificationService.EVENT_ORDER_PAID_NOTIFICATION + ":" + id + ":" + time,
                Map.of("orderId", id, "eventVersion", time.toString()));
            if (type == PaymentBizType.CAR_FINAL_PAYMENT && "ready_for_delivery".equals(resolveFinalPaymentStage(id))) {
                outboxService.append("car_order", id,
                    SalesmanBusinessNotificationService.EVENT_ORDER_READY_FOR_DELIVERY_NOTIFICATION,
                    SalesmanBusinessNotificationService.EVENT_ORDER_READY_FOR_DELIVERY_NOTIFICATION + ":" + id + ":" + time,
                    Map.of("orderId", id, "eventVersion", time.toString()));
            }
        }
    }

    private String resolveFinalPaymentStage(Long orderId) {
        CarOrder order = carOrderMapper.selectById(orderId);
        CarOrderInfo info = carOrderInfoMapper.selectById(orderId);
        if (order != null && PaymentType.LOAN.equals(order.getPaymentType())) {
            String financeStatus = info == null ? null : info.getRepaymentStatus();
            if (financeStatus == null || !List.of("funded", "repaying", "settled").contains(financeStatus)) {
                return "wait_bank_funding";
            }
        }
        // 全款付清或贷款放款后都必须先归档购车发票，之后才能办理临牌。
        return "wait_invoice";
    }

    private int markAccessoryPaid(Long orderId, LocalDateTime paidTime, PaymentTransaction transaction) {
        DistAccessoryOrder order = require(accessoryOrderMapper.selectById(orderId), "配件订单不存在");
        int rows = accessoryOrderMapper.update(null, new LambdaUpdateWrapper<DistAccessoryOrder>()
            .eq(DistAccessoryOrder::getId, orderId)
            .eq(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.WAIT_PAY.getCode())
            .and(w -> w.isNull(DistAccessoryOrder::getPaymentExpireTime)
                .or().gt(DistAccessoryOrder::getPaymentExpireTime, paidTime))
            .set(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.PAID.getCode())
            .set(DistAccessoryOrder::getPaidAt, paidTime)
            .set(DistAccessoryOrder::getPayType, transaction != null && "alipay".equals(transaction.getPaymentMethod()) ? 1 : 0));
        if (rows == 1) {
            // Only delete entries still locked by this order; newer cart data remains untouched.
            cartService.removeOrderItems(orderId, order.getUserId());
        }
        return rows;
    }

    private void rollbackPaid(PaymentBizType type, Long id) {
        if(isCarPayment(type)) {
            var order=require(carOrderMapper.selectByIdForUpdate(id),"购车订单不存在");
            if(CarOrderStatus.CANCELED.equals(order.getOrderStatus())) {
                if(order.getDeliveredTime()!=null) throw new ServiceException("已取消订单存在交付冲突，需售后复核");
                return; // 保留取消、合同及付款审计事实；退款成功不恢复待付款或未签合同阶段。
            }
        }
        int rows = switch(type) {
            case CAR_ORDER -> carOrderMapper.update(null,new LambdaUpdateWrapper<CarOrder>().eq(CarOrder::getId,id).isNull(CarOrder::getDeliveredTime).isNotNull(CarOrder::getOrderPaidTime).eq(CarOrder::getOrderStatus,CarOrderStatus.PROCESSING).set(CarOrder::getOrderPaidTime,null).set(CarOrder::getOrderStatus,CarOrderStatus.PENDING));
            case CAR_DEPOSIT -> carOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
                .eq(CarOrder::getId, id)
                .isNull(CarOrder::getDeliveredTime)
                .isNull(CarOrder::getFinalPaymentPaidTime)
                .isNotNull(CarOrder::getDepositPaidTime)
                .set(CarOrder::getDepositPaidTime, null)
                .set(CarOrder::getPurchaseStage, "wait_deposit"));
            case CAR_FINAL_PAYMENT -> carOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
                .eq(CarOrder::getId, id)
                .isNull(CarOrder::getDeliveredTime)
                .isNotNull(CarOrder::getFinalPaymentPaidTime)
                .set(CarOrder::getFinalPaymentPaidTime, null)
                .set(CarOrder::getOrderPaidTime, null)
                .set(CarOrder::getOrderStatus, CarOrderStatus.PENDING)
                .set(CarOrder::getPurchaseStage, "wait_final_payment"));
            case CAR_REPAYMENT -> repaymentMapper.update(null,new LambdaUpdateWrapper<CarOrderRepaymentRecord>().eq(CarOrderRepaymentRecord::getId,id).eq(CarOrderRepaymentRecord::getStatus,"paid").set(CarOrderRepaymentRecord::getStatus,"unpaid").set(CarOrderRepaymentRecord::getPaidTime,null));
            case ACCESSORY_ORDER -> accessoryOrderMapper.update(null,new LambdaUpdateWrapper<DistAccessoryOrder>().eq(DistAccessoryOrder::getId,id).eq(DistAccessoryOrder::getOrderStatus,AccessoryOrderStatus.PAID.getCode()).set(DistAccessoryOrder::getOrderStatus,AccessoryOrderStatus.WAIT_PAY.getCode()).set(DistAccessoryOrder::getPaidAt,null));
            case CHARGING_ORDER -> chargingOrderMapper.update(null,new LambdaUpdateWrapper<DistChargingOrder>().eq(DistChargingOrder::getId,id).eq(DistChargingOrder::getPayStatus,PayStatus.PAID).set(DistChargingOrder::getPayStatus,PayStatus.UNPAID).set(DistChargingOrder::getPayTime,null));
            case MAINTENANCE_ORDER -> maintenanceOrderMapper.update(null,new LambdaUpdateWrapper<DistMaintenanceOrder>().eq(DistMaintenanceOrder::getId,id).eq(DistMaintenanceOrder::getPayStatus,"1").set(DistMaintenanceOrder::getPayStatus,"0"));
            case RESCUE_ORDER -> rescueOrderMapper.update(null,new LambdaUpdateWrapper<DistRescueOrder>().eq(DistRescueOrder::getId,id).eq(DistRescueOrder::getPayStatus,"1").set(DistRescueOrder::getPayStatus,"0").set(DistRescueOrder::getPaidTime,null));
            case INSURANCE_POLICY -> insurancePolicyMapper.update(null,new LambdaUpdateWrapper<CarInsurancePolicy>().eq(CarInsurancePolicy::getId,id).eq(CarInsurancePolicy::getPayStatus,"1").set(CarInsurancePolicy::getPayStatus,"2"));
        }; if(rows!=1) throw new ServiceException("业务订单状态已变化，不能退款");
    }


    /**
     * Reverse open after-sale commission ledgers before invoking the refund channel. The conditional update
     * competes with settlement assignment on the same ledger status, so a refund and a payout cannot both win.
     */
    private void prepareAfterSaleCommissionRefund(PaymentBizType type, Long orderId) {
        String sourceType = afterSaleCommissionSourceType(type);
        if (sourceType == null) {
            return;
        }
        financeLedgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getSourceType, sourceType)
            .eq(DistFinanceLedger::getSourceId, orderId)
            .in(DistFinanceLedger::getLedgerStatus, "pending", "available")
            .set(DistFinanceLedger::getLedgerStatus, "reversed"));
        long lockedLedgerCount = financeLedgerMapper.selectCount(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getSourceType, sourceType)
            .eq(DistFinanceLedger::getSourceId, orderId)
            .in(DistFinanceLedger::getLedgerStatus,
                "settling", "settled", "withdrawing", "withdrawn"));
        if (lockedLedgerCount > 0) {
            throw new ServiceException("该售后订单佣金已进入结算或提现流程，请先完成财务冲正后再退款");
        }
    }

    private String afterSaleCommissionSourceType(PaymentBizType type) {
        return switch (type) {
            case MAINTENANCE_ORDER -> "maintenance_order_commission";
            case RESCUE_ORDER -> "rescue_order_commission";
            default -> null;
        };
    }

    /** 当前订单行锁裁决交付与退款；已交付购车订单一律禁止退款。 */
    private void assertRefundable(PaymentBizType type, Long id) {
        if (!isCarPayment(type)) return;
        CarOrder order = require(carOrderMapper.selectByIdForUpdate(id), "购车订单不存在");
        if (order.getDeliveredTime() != null || CarOrderStatus.COMPLETED.equals(order.getOrderStatus())) {
            throw new ServiceException("已交付购车订单不能退款");
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void assertCarDeliveryAllowed(Long orderId) {
        require(carOrderMapper.selectByIdForUpdate(orderId), "购车订单不存在");
        List<Long> refunding;
        if (transactionManager == null) {
            refunding = transactionMapper.selectCarRefundingIds(orderId);
        } else {
            // 外层订单锁阻止同订单新增退款/完成退款核销。独立只读事务读取已提交最新状态，
            // 既绕开外层 RR 旧快照，也避免 FOR UPDATE 的范围锁阻塞相邻订单。
            var reader = new TransactionTemplate(transactionManager);
            reader.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            reader.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
            reader.setReadOnly(true);
            refunding = reader.execute(status -> transactionMapper.selectCarRefundingIds(orderId));
        }
        if (refunding == null) throw new ServiceException("无法确认订单退款状态");
        if (!refunding.isEmpty()) {
            // 包括渠道失败但尚未财务处置的退款，不能因重试失败恢复交付。
            throw new ServiceException("订单退款尚未结清，不能交付车辆");
        }
    }

    private boolean isCarPayment(PaymentBizType type) {
        return type == PaymentBizType.CAR_ORDER || type == PaymentBizType.CAR_DEPOSIT
            || type == PaymentBizType.CAR_FINAL_PAYMENT;
    }

    private PaymentTransaction latest(PaymentBizType type,Long id){return transactionMapper.selectOne(new LambdaQueryWrapper<PaymentTransaction>().eq(PaymentTransaction::getBizType,type.getCode()).eq(PaymentTransaction::getBizId,id).orderByDesc(PaymentTransaction::getId).last("LIMIT 1"),false);}
    private PaymentTransaction latestPending(PaymentBizType type,Long id){return transactionMapper.selectOne(new LambdaQueryWrapper<PaymentTransaction>().eq(PaymentTransaction::getBizType,type.getCode()).eq(PaymentTransaction::getBizId,id).eq(PaymentTransaction::getStatus,PENDING).orderByDesc(PaymentTransaction::getId).last("LIMIT 1 FOR UPDATE"),false);}
    private PaymentTransaction requireTransaction(Long userId,String no){PaymentTransaction t=transactionMapper.selectOne(new LambdaQueryWrapper<PaymentTransaction>().eq(PaymentTransaction::getTradeNo,no).eq(PaymentTransaction::getPayerUserId,userId).last("LIMIT 1"));if(t==null)throw new ServiceException("支付交易不存在");return t;}
    private PaymentTransactionVO toVo(PaymentTransaction t) {
        PaymentTransactionVO v = new PaymentTransactionVO();
        v.setId(t.getId()); v.setTradeNo(t.getTradeNo()); v.setBizType(t.getBizType()); v.setBizId(t.getBizId()); v.setBizNo(t.getBizNo());
        v.setPaymentMethod(t.getPaymentMethod()); v.setPaymentEnvironment(t.getPaymentEnvironment()); v.setAmountCents(t.getAmountCents());
        v.setStatus(t.getStatus()); v.setPaidTime(t.getPaidTime()); v.setRefundedTime(t.getRefundedTime());
        v.setExpireAt(t.getExpiresAt()); v.setBusinessSettled(t.getBusinessSettled());
        return v;
    }
    private String nextNo(String p){return p+NO_TIME.format(LocalDateTime.now())+UUID.randomUUID().toString().replace("-","").substring(0,8).toUpperCase();}
    private Target target(String no,long amount){if(amount<=0)throw new ServiceException("订单应付金额必须大于0");return new Target(no,amount,false);}
    private long cents(BigDecimal amount){try{return amount==null?0:amount.movePointRight(2).longValueExact();}catch(ArithmeticException e){throw new ServiceException("订单金额精度不合法");}}
    private long value(Long value){return value==null?0:value;}
    private void assertOwner(Long actual,Long expected){if(!Objects.equals(actual,expected))throw new ServiceException("无权支付该订单");}
    private void assertCarOwner(Long user,CarOrder order){if(!Objects.equals(user,order.getUserId())&&!Objects.equals(user,order.getCustomerUserId()))throw new ServiceException("无权支付该购车订单");}
    private <T>T require(T value,String message){if(value==null)throw new ServiceException(message);return value;}
    private record Target(String bizNo,long amountCents,boolean zeroAmountSettlement){}
}
