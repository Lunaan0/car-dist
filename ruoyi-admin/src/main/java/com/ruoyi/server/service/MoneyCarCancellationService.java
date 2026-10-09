package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.entity.domain.*;
import com.ruoyi.server.entity.vo.CarOrderCancellationVO;
import com.ruoyi.server.enums.*;
import com.ruoyi.server.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.*;

/** 未交付车主取消与原路退款共用一个事务；渠道执行由原退款队列在提交后处理。 */
@Service
@RequiredArgsConstructor
public class MoneyCarCancellationService {
    private final DistOrderMapper orders;
    private final CarOrderInfoMapper infos;
    private final PaymentTransactionMapper payments;
    private final PaymentRefundMapper refunds;
    private final CarOrderCancellationMapper cancellations;
    private final IUniversalPaymentService paymentService;
    private final VehicleReservationService vehicles;
    private final OrderPrepaidCommissionService prepaid;
    private final OwnerReferralProgramService referral;
    private final IBusinessOutboxService outbox;

    @Transactional(rollbackFor=Exception.class)
    public CarOrderCancellationVO cancel(Long userId, Long orderId, String reason) {
        var order = requireOwner(userId, orderId);
        if (reason == null || reason.isBlank() || reason.trim().length()>255) throw new ServiceException("请填写255字以内的取消原因");
        var existing = cancellations.selectByOrderForUpdate(orderId);
        if (existing != null) return view(existing);
        if (order.getDeliveredTime()!=null || CarOrderStatus.COMPLETED.equals(order.getOrderStatus())) throw new ServiceException("已交付购车订单不能退款");
        if (CarOrderStatus.CANCELED.equals(order.getOrderStatus())) throw new ServiceException("历史订单已取消，请核查原退款记录");
        if (order.getOrderStatus()==null || !Set.of(CarOrderStatus.PENDING,CarOrderStatus.PROCESSING).contains(order.getOrderStatus())) throw new ServiceException("当前订单不能直接取消");
        // 真实关单独立保留渠道事实。必须先关单再锁付款流水，避免独立关单事务等待本事务自己的锁。
        for (var type: List.of(PaymentBizType.CAR_ORDER,PaymentBizType.CAR_DEPOSIT,PaymentBizType.CAR_FINAL_PAYMENT)) {
            paymentService.closePendingPaymentInTransaction(type,orderId,"OWNER_CANCEL_REFUND");
        }
        var facts=payments.selectCarPaymentsForUpdate(orderId);
        if(facts.stream().anyMatch(p->"REFUNDING".equals(p.getStatus()))) throw new ServiceException("已有退款处理中，请先核查原退款申请");
        assertRecordedPayments(order,facts);
        var toRefund=facts.stream().filter(p->"PAID".equals(p.getStatus())).toList();
        long total=0;
        for(var payment:toRefund) {
            if(payment.getAmountCents()==null || payment.getAmountCents()<=0 || payment.getPaidTime()==null) throw new ServiceException("原付款事实不完整，需后台复核");
            total=Math.addExact(total,payment.getAmountCents());
        }
        LocalDateTime now=LocalDateTime.now();
        var cancellation=new CarOrderCancellation(); cancellation.setOrderId(orderId); cancellation.setApplicantUserId(userId);
        cancellation.setReason(reason.trim()); cancellation.setInitialAmountCents(total); cancellation.setTotalAmountCents(total);
        cancellation.setRefundedAmountCents(0L); cancellation.setRefundStatus(total==0?"SUCCESS":"PROCESSING");
        cancellation.setCreateTime(now); cancellation.setUpdateTime(now);
        try { cancellation.setPaymentIdsJson(new ObjectMapper().writeValueAsString(toRefund.stream().map(PaymentTransaction::getId).toList())); }
        catch(JsonProcessingException error) { throw new ServiceException("保存取消退款快照失败"); }
        if(cancellations.insert(cancellation)!=1) throw new ServiceException("保存取消退款申请失败");
        // 取消是持久业务事实，保留原付款与合同时间作审计；异步退款不得把订单改回待付款。
        if(orders.update(null,new LambdaUpdateWrapper<CarOrder>().eq(CarOrder::getId,orderId)
            .eq(CarOrder::getOrderStatus,order.getOrderStatus()).isNull(CarOrder::getDeliveredTime)
            .set(CarOrder::getOrderStatus,CarOrderStatus.CANCELED).set(CarOrder::getPurchaseStage,"cancelled")
            .set(CarOrder::getCancelledTime,now).set(CarOrder::getRemark,reason.trim()).set(CarOrder::getUpdateBy,"owner-cancel-refund"))!=1) throw new ServiceException("订单状态已变化");
        MoneyCarRefundNotificationService.appendCancellationProgress(outbox,cancellation,"CANCELLED");
        for(var payment:toRefund) paymentService.queueCarCancellationRefund(cancellation.getId(),payment.getId(),reason.trim());
        // 进入结算/提现的奖励不能只写备注后放行退款；需先财务处置，异常使本次取消与退款整体回滚。
        prepaid.reverseUnsettledCommissionForCancellation(orderId,reason.trim(),"owner-cancel-refund");
        vehicles.releaseForOrder(orderId,"车主取消退款");
        if(PaymentType.FREE_CAR.equals(order.getPaymentType())) referral.releaseBeforeContract(orderId);
        outbox.append("car_order",orderId,"CAR_ORDER_CANCELLED","CAR_ORDER_CANCELLED:"+orderId,
            Map.of("orderId",orderId,"reason",reason.trim(),"cancellationId",cancellation.getId()));
        outbox.append("car_order",orderId,SalesmanBusinessNotificationService.EVENT_ORDER_CANCELLED_NOTIFICATION,
            SalesmanBusinessNotificationService.EVENT_ORDER_CANCELLED_NOTIFICATION+":"+orderId+":cancelled",
            Map.of("orderId",orderId,"eventVersion","cancelled","reason",reason.trim()));
        paymentService.refreshCarCancellation(orderId);
        return view(cancellations.selectByOrderForUpdate(orderId));
    }

    @Transactional(rollbackFor=Exception.class)
    public CarOrderCancellationVO get(Long userId,Long orderId) {
        requireOwner(userId,orderId);
        var record=cancellations.selectByOrderForUpdate(orderId);
        return record==null?null:view(record);
    }

    private CarOrder requireOwner(Long userId,Long orderId) {
        if(userId==null || orderId==null) throw new ServiceException("请先登录并选择订单");
        var order=orders.selectByIdForUpdate(orderId);
        Long ownerId=order==null?null:order.getCustomerUserId()==null?order.getUserId():order.getCustomerUserId();
        if(order==null || !Objects.equals(userId,ownerId)) throw new ServiceException("订单不存在或无权取消");
        return order;
    }

    /** 已付款时间不能替代可退款流水，历史线下收款留给后台复核；零元结算不伪造现金。 */
    private void assertRecordedPayments(CarOrder order,List<PaymentTransaction> facts) {
        if(order.getDepositPaidTime()!=null) {
            if(order.getDepositAmountCents()==null || order.getDepositAmountCents()<=0
                || !matchesPaidFact(facts,"CAR_DEPOSIT",order.getDepositPaidTime(),order.getDepositAmountCents())) throw new ServiceException("定金缺少匹配的原支付流水，需后台复核");
        }
        if(order.getFinalPaymentPaidTime()!=null) {
            var info=infos.selectById(order.getId());
            if(info==null) throw new ServiceException("尾款缺少费用快照，需后台复核");
            Long upfront=info.getUpfrontPaymentCents()==null?info.getDownPaymentCents():info.getUpfrontPaymentCents();
            if(upfront==null || upfront<0) throw new ServiceException("尾款费用快照无效");
            long remaining=Math.max(0L,upfront-(PaymentType.FREE_CAR.equals(order.getPaymentType())?0L:Objects.requireNonNullElse(order.getDepositAmountCents(),0L)));
            if(remaining>0 && !matchesPaidFact(facts,"CAR_FINAL_PAYMENT",order.getFinalPaymentPaidTime(),remaining)) throw new ServiceException("尾款缺少匹配的原支付流水，需后台复核");
        } else if(order.getOrderPaidTime()!=null && !PaymentType.FREE_CAR.equals(order.getPaymentType())
            && !matchesPaidFact(facts,"CAR_ORDER",order.getOrderPaidTime(),null)) {
            throw new ServiceException("整单收款缺少原支付流水，需后台复核");
        }
    }

    private boolean matchesPaidFact(List<PaymentTransaction> facts,String type,LocalDateTime paidTime,Long expectedAmount) {
        // DATETIME 通常精确到秒；历史已退款流水不能冒充后一次线下收款的原付款。
        return facts.stream().anyMatch(fact->type.equals(fact.getBizType())
            && Set.of("PAID","REFUNDED").contains(String.valueOf(fact.getStatus()))
            && fact.getPaidTime()!=null && fact.getAmountCents()!=null && fact.getAmountCents()>0
            && (expectedAmount==null || expectedAmount.equals(fact.getAmountCents()))
            && paidTime.truncatedTo(java.time.temporal.ChronoUnit.SECONDS).equals(fact.getPaidTime().truncatedTo(java.time.temporal.ChronoUnit.SECONDS)));
    }

    private CarOrderCancellationVO view(CarOrderCancellation record) {
        var paymentById=new HashMap<Long,PaymentTransaction>();
        for(var payment:payments.selectCarPaymentsForUpdate(record.getOrderId())) paymentById.put(payment.getId(),payment);
        var items=new ArrayList<CarOrderCancellationVO.RefundItem>();
        for(var refund:refunds.selectByCancellationForUpdate(record.getId())) {
            var payment=paymentById.get(refund.getTransactionId());
            if(payment==null) throw new ServiceException("取消退款关联不完整");
            String status="SUCCESS".equals(refund.getStatus()) && !"REFUNDED".equals(payment.getStatus())?"SUCCESS_PENDING_SETTLEMENT":refund.getStatus();
            items.add(new CarOrderCancellationVO.RefundItem(payment.getBizType(),payment.getTradeNo(),refund.getRefundNo(),refund.getAmountCents(),status));
        }
        return new CarOrderCancellationVO(record.getId(),record.getOrderId(),record.getReason(),record.getRefundStatus(),
            record.getTotalAmountCents(),record.getRefundedAmountCents(),record.getCreateTime(),List.copyOf(items));
    }
}
