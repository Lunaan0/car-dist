package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/**
 * 充电类型 —— 数据库存 TINYINT 数字
 */
@Getter
public enum ChargeType implements BaseEnum<Integer> {

    FAST(0, "快充"),
    SLOW(1, "慢充");

    @EnumValue
    private final Integer code;

    @JsonValue
    private final String message;

    ChargeType(Integer code, String message) {
        this.code = code;
        this.message = message;
    }

    public static ChargeType getByCode(Integer code) {
        for (ChargeType value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}