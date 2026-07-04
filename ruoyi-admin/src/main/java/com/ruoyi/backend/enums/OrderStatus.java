package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * @author Liuwl
 * @since 2026/7/4
 */
public enum OrderStatus implements BaseEnum<Integer>{
    WAIT_PAY(0, "待支付"),
    CHARGING(1, "进行中"),
    COMPLETED(2, "已完成"),
    CANCELED(3, "已取消");
    @JsonValue
    @EnumValue
    private final Integer code;
    private final String message;
    OrderStatus(Integer code, String message) {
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
