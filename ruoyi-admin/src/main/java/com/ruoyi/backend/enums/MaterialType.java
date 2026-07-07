package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 营销素材类型
 *
 * @author Liuwl
 * @since 2026/7/7
 */
@Getter
@AllArgsConstructor
public enum MaterialType implements BaseEnum<String> {
    POSTER("poster", "海报"),
    VIDEO("video", "短视频"),
    ARTICLE("article", "推广文案");

    @EnumValue
    @JsonValue
    private final String code;

    private final String message;

    public static MaterialType getByCode(String code) {
        if (code == null) {
            return null;
        }
        for (MaterialType value : values()) {
            if (value.code.equalsIgnoreCase(code)) {
                return value;
            }
        }
        return null;
    }
}
