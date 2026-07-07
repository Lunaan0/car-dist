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
public enum GrantStatus implements BaseEnum<String>{
    PENDING_EFFECTIVE("pending_effective","待生效"),
    LOCKED("locked","锁定中"),
    ACTIVE("active","已生效");
    @EnumValue
    private final String code;
    @JsonValue
    private final String message;

}
