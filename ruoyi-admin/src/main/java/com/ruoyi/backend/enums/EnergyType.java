package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

@Getter
public enum EnergyType implements BaseEnum<Integer> {

    FUEL(0, "纯燃油"),
    EV(1, "纯电动"),
    PHEV(2, "插电混动"),
    HEV(3, "油电混动"),
    EREV(4, "增程式"),
    FCEV(5, "氢燃料电池");

    @EnumValue
    private final Integer code;

    @JsonValue
    private final String message;

    EnergyType(Integer code, String message) {
        this.code = code;
        this.message = message;
    }
}