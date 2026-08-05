package com.ruoyi.backend.service.payment;

import com.ruoyi.backend.entity.domain.PaymentTransaction;
import com.ruoyi.backend.enums.PaymentMethod;

/**
 * 渠道适配器。新增支付宝或银行卡时实现本接口，不修改订单适配逻辑。
 * create 与 close 必须以平台 tradeNo 保证幂等，网络重试不得产生或关闭另一笔渠道交易。
 */
public interface PaymentChannel {
    PaymentMethod getMethod();
    void create(PaymentTransaction transaction);
    void close(PaymentTransaction transaction);
    void refund(PaymentTransaction transaction);
}
