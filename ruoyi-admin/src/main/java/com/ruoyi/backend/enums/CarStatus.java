package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/**
 * @author Liuwl
 * @since 2026/7/1
 */
@Getter
public enum CarStatus implements BaseEnum<Integer>{
    NEW(0,"新车"),
    USED(1,"二手车"),
    RENT(2,"以租代购");
    @EnumValue
    private final Integer code;
    @JsonValue
    private final String message;
    CarStatus(Integer code, String name) {
        this.code = code;
        this.message = name;
    }
}
