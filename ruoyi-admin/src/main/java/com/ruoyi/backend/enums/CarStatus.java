package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/**
 * @author Liuwl
 * @since 2026/7/1
 */
@Getter
public enum CarStatus {
    NEW(0,"新车"),
    USED(1,"二手车"),
    RENT(2,"以租代购");
    @JsonValue
    @EnumValue
    private final Integer code;
    private final String name;
    CarStatus(Integer code, String name) {
        this.code = code;
        this.name = name;
    }
    public static CarStatus getByCode(Integer code) {
        for (CarStatus value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
    public static CarStatus getByName(String name) {
        for (CarStatus value : values()) {
            if (value.name.equals(name)) {
                return value;
            }
        }
        return null;
    }
}
