package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 通用权限开关：0 不允许，1 允许
 *
 * @author Liuwl
 * @since 2026/7/7
 */
@Getter
@AllArgsConstructor
public enum CommonPowerStatus implements BaseEnum<Integer> {
    DISABLED(0, "不允许"),
    ENABLED(1, "允许");

    @EnumValue
    @JsonValue
    private final Integer code;

    private final String message;
}
