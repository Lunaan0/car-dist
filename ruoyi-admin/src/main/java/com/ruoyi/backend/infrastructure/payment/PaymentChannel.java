package com.ruoyi.backend.infrastructure.payment;

import com.ruoyi.backend.entity.domain.PaymentTransaction;
import com.ruoyi.backend.enums.PaymentMethod;

/**
 * 支付渠道基础设施适配器契约。
 *
 * <p>新增支付宝或银行卡时实现本接口，不修改订单的金额、权限或状态规则。{@code create} 与
 * {@code close} 必须以平台 {@code tradeNo} 保证幂等，网络重试不得产生或关闭另一笔渠道交易。</p>
 */
public interface PaymentChannel {
    PaymentMethod getMethod();
    void create(PaymentTransaction transaction);
    void close(PaymentTransaction transaction);
    void refund(PaymentTransaction transaction);
}
