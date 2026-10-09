package com.ruoyi.server.service;

import com.ruoyi.server.entity.dto.PaymentCreateDTO;
import com.ruoyi.server.entity.dto.PaymentRefundDTO;
import com.ruoyi.server.entity.vo.PaymentTransactionVO;
import com.ruoyi.server.enums.PaymentBizType;

/** 面向所有应收业务的统一支付服务。 */
public interface IUniversalPaymentService {
    PaymentTransactionVO create(Long payerUserId, PaymentCreateDTO dto);
    PaymentTransactionVO getLatest(Long payerUserId, String bizType, Long bizId);
    java.util.Map<String, Object> quote(Long payerUserId, String bizType, Long bizId);
    PaymentTransactionVO getTransaction(Long payerUserId, String tradeNo);
    void reconcilePayment(String tradeNo);
    void reconcileRefund(Long refundId);
    void confirmMock(Long payerUserId, String tradeNo);
    void refund(Long payerUserId, String tradeNo, PaymentRefundDTO dto);

    /** 交付事务内先锁订单，再以当前读确认没有未结清退款；禁止仅依据已付款时间交付。 */
    void assertCarDeliveryAllowed(Long orderId);

    /** 仅供已有订单取消事务按服务端锁定的原支付归集退款，返回固定退款流水。 */
    com.ruoyi.server.entity.domain.PaymentRefund queueCarCancellationRefund(Long cancellationId, Long paymentId, String reason);

    /** 订单锁内汇总资金事实；SUCCESS 需每笔渠道成功且原支付已完成本地核销。 */
    void refreshCarCancellation(Long orderId);

    /** 判断业务是否曾经产生过成功或正在退款的支付事实。 */
    boolean hasSuccessfulPayment(PaymentBizType bizType, Long bizId);

    /**
     * 关闭一个业务单据当前尚未支付的交易。调用方必须在更新业务金额前调用，
     * 以免旧金额仍可通过支付渠道完成付款。
     */
    void closePendingPayment(PaymentBizType bizType, Long bizId, String reason);

    /** 在调用方已有事务内关闭待支付交易，供订单取消和车辆释放使用。 */
    void closePendingPaymentInTransaction(PaymentBizType bizType, Long bizId, String reason);

    /** 后台终止已付定金订单时执行整笔定金退款；当前 Mock 环境支持，真实渠道由支付适配器负责。 */
    void refundCarDepositForOrder(Long orderId, String reason);
}
