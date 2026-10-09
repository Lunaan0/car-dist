package com.ruoyi.server.mq;

/**
 * 业务事件类型的稳定内部契约。
 *
 * <p>业务服务应优先使用这些常量或 IBusinessOutboxService 提供的类型化构造方法，
 * 不要在业务代码中重复拼接事件名和幂等键。</p>
 */
public final class BusinessEventTypes {
    public static final String PAYMENT_COMPLETED = "PAYMENT_COMPLETED";
    public static final String PAYMENT_REFUNDED = "PAYMENT_REFUNDED";
    public static final String CAR_DEPOSIT_PAID = "CAR_DEPOSIT_PAID";
    public static final String CAR_FINAL_PAYMENT_PAID = "CAR_FINAL_PAYMENT_PAID";
    public static final String QIZONG_CALLBACK_RECEIVED = "QIZONG_CALLBACK_RECEIVED";
    public static final String DIRECT_COMMISSION_AUTO_SETTLE_REQUESTED = "DIRECT_COMMISSION_AUTO_SETTLE_REQUESTED";

    private BusinessEventTypes() {
    }
}
