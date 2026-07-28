package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 车主首页内容位类型。
 */
@Getter
@AllArgsConstructor
public enum HomeContentType implements BaseEnum<String> {
    AD("ad", "广告"),
    VIDEO("video", "默认视频"),
    MANUAL("manual", "使用手册");

    @EnumValue
    @JsonValue
    private final String code;

    private final String message;

    public static HomeContentType getByCode(String code) {
        if (code == null) {
            return null;
        }
        for (HomeContentType value : values()) {
            if (value.code.equalsIgnoreCase(code)) {
                return value;
            }
        }
        return null;
    }
}
