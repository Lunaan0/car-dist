package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * @author Liuwl
 * @since 2026/7/7
 */
@Getter
@AllArgsConstructor
public enum CommonStatus implements BaseEnum<Integer>{
    ENABLED(0, "正常"),
    DISABLED(1, "停用");

    @EnumValue
    private final Integer code;
    @JsonValue
    private final String message;
}
