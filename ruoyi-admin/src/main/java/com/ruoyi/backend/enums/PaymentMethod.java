package com.ruoyi.backend.enums;

import com.ruoyi.common.exception.ServiceException;

/** 付款方式；当前仅微信通道实现 Mock 联调，其他方式预留为独立渠道。 */
public enum PaymentMethod {
    WECHAT("wechat"),
    ALIPAY("alipay"),
    BANK_CARD("bank_card");

    private final String code;

    PaymentMethod(String code) { this.code = code; }
    public String getCode() { return code; }

    public static PaymentMethod fromCode(String code) {
        for (PaymentMethod method : values()) {
            if (method.code.equalsIgnoreCase(code == null ? "" : code.trim())) return method;
        }
        throw new ServiceException("不支持的支付方式");
    }
}
