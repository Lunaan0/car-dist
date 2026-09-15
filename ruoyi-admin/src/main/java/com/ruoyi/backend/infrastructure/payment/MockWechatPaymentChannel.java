package com.ruoyi.backend.infrastructure.payment;

import com.ruoyi.backend.entity.domain.PaymentTransaction;
import com.ruoyi.backend.enums.PaymentEnvironment;
import com.ruoyi.backend.enums.PaymentMethod;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.stereotype.Component;

/**
 * 微信 Mock 支付渠道。
 *
 * <p>该渠道仅构造与真实渠道相同的待支付状态，支付成功由受控 Mock 接口模拟。真实微信支付必须
 * 替换为带商户私钥签名、平台证书验签和回调验签的独立实现，不能把模拟成功接口暴露到生产环境。</p>
 */
@Component
public class MockWechatPaymentChannel implements PaymentChannel {
    @Override
    public PaymentMethod getMethod() { return PaymentMethod.WECHAT; }

    @Override
    public void create(PaymentTransaction transaction) {
        if (!PaymentEnvironment.MOCK.getValue().equals(transaction.getPaymentEnvironment())) {
            throw new ServiceException("微信生产通道尚未完成商户凭证、签名及回调验签配置");
        }
        transaction.setRequestPayload("{\"channel\":\"wechat\",\"mode\":\"mock\"}");
        transaction.setResponsePayload("{\"tradeState\":\"NOTPAY\"}");
    }

    @Override
    public void close(PaymentTransaction transaction) {
        if (!PaymentEnvironment.MOCK.getValue().equals(transaction.getPaymentEnvironment())) {
            throw new ServiceException("微信生产渠道尚未完成关单接口接入");
        }
        // Mock 渠道没有外部订单；重复关闭保持成功，与真实渠道的幂等契约一致。
    }

    @Override
    public void refund(PaymentTransaction transaction) {
        if (!PaymentEnvironment.MOCK.getValue().equals(transaction.getPaymentEnvironment())) {
            throw new ServiceException("微信生产退款通道尚未完成商户接口接入");
        }
    }
}
