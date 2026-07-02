package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/**
 * @author Liuwl
 * @since 2026/7/2
 */
@Getter
public enum CategoryType {
    ORIGINAL_ACCESSORY(1,"原厂配件"),
    REPLACEMENT_ACCESSORY(2,"副厂替换"),
    BESIDE_PRODUCT(3,"周边精品");
    @JsonValue
    @EnumValue
    private final Integer code;

    private final String name;

    CategoryType(Integer code, String name) {
        this.code = code;
        this.name = name;
    }

    public static CategoryType getByCode(Integer code) {
        for (CategoryType value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }

    public static CategoryType getByName(String name) {
        for (CategoryType value : values()) {
            if (value.name.equals(name)) {
                return value;
            }
        }
        return null;
    }

}
