package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * @author Liuwl
 * @since 2026/7/4
 */
public enum ChargingOperatorType implements BaseEnum<Integer>{
    SELF_OPERATION(0, "自营"),
    JOIN_OPERATION(1, "加盟"),
    THIRD_OPERATION(2, "第三方");
    @JsonValue
    @EnumValue
    private final Integer code;
    private final String message;
    ChargingOperatorType(Integer code, String message) {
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
