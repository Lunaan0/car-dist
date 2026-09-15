package com.ruoyi.backend.infrastructure.payment;

import com.ruoyi.backend.entity.domain.PaymentTransaction;
import com.ruoyi.backend.enums.PaymentMethod;
import com.ruoyi.common.exception.ServiceException;

/** 对尚未接入的渠道提供显式失败语义，禁止错误地落入微信 Mock 流程。 */
public class DisabledPaymentChannel implements PaymentChannel {
    private final PaymentMethod method;
    public DisabledPaymentChannel(PaymentMethod method) { this.method = method; }
    @Override public PaymentMethod getMethod() { return method; }
    @Override public void create(PaymentTransaction transaction) { throw disabled(); }
    @Override public void close(PaymentTransaction transaction) { throw disabled(); }
    @Override public void refund(PaymentTransaction transaction) { throw disabled(); }
    private ServiceException disabled() { return new ServiceException(method.getCode() + "支付渠道尚未启用"); }
}
