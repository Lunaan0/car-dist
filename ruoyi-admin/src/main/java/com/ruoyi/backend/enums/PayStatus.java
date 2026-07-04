package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * @author Liuwl
 * @since 2026/7/4
 */
public enum PayStatus implements BaseEnum<Integer>{
    UNPAID(0,"未支付"),
    PAID(1,"已支付"),
    REFUNDING(2,"退款中"),
    REFUNDED(3,"已退款");
     PayStatus(Integer code, String message) {
        this.code = code;
        this.message = message;
    }
    @JsonValue
    @EnumValue
    private final Integer code;
    private final String message;
    @Override
    public Integer getCode() {
        return code;
    }

    @Override
    public String getMessage() {
        return message;
    }
}
