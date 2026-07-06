package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/**
 * 电流类型 —— 数据库存 TINYINT 数字
 */
@Getter
public enum CurrentType implements BaseEnum<Integer> {

    DC(0, "直流"),
    AC(1, "交流");

    @EnumValue
    private final Integer code;

    @JsonValue
    private final String message;

    CurrentType(Integer code, String message) {
        this.code = code;
        this.message = message;
    }

    public static CurrentType getByCode(Integer code) {
        for (CurrentType value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}