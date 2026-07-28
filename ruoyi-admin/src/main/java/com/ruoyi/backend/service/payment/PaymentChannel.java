package com.ruoyi.backend.service.payment;

import com.ruoyi.backend.entity.domain.PaymentTransaction;
import com.ruoyi.backend.enums.PaymentMethod;

/** 渠道适配器。新增支付宝或银行卡时实现本接口，不修改订单适配逻辑。 */
public interface PaymentChannel {
    PaymentMethod getMethod();
    void create(PaymentTransaction transaction);
    void refund(PaymentTransaction transaction);
}
