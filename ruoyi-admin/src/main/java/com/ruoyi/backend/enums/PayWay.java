package com.ruoyi.backend.enums;

/**
 * @author Liuwl
 * @since 2026/7/4
 */
public enum PayWay implements BaseEnum<Integer>{
    WECHAT(0,"微信"),
    ALIPAY(1,"支付宝");

    private final Integer code;
    private final String message;
    PayWay(Integer code, String message) {
        this.code = code;
        this.message = message;
    }

    @Override
    public Integer getCode() {
        return code;
    }

    @Override
    public String getMessage() {
        return message;
    }
}
