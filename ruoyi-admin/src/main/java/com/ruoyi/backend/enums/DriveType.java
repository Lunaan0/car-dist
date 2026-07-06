package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

@Getter
public enum DriveType implements BaseEnum<Integer> {

    FWD(0, "前置前驱"),
    RWD(1, "前置后驱"),
    AWD(2, "全时四驱"),
    FOUR_WHEEL(3, "分时四驱");

    @EnumValue
    private final Integer code;

    @JsonValue
    private final String message;

    DriveType(Integer code, String message) {
        this.code = code;
        this.message = message;
    }
}