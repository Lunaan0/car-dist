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
    VIDEO("video", "学习视频"),
    MANUAL("manual", "使用手册");

    @EnumValue
    @JsonValue
    private final String code;

    private final String message;

    public static HomeContentType getByCode(String code) {
        if (code == null) {
            return null;
        }
        // 兼容曾经把外部广告错误保存为独立类型的版本；新数据统一保存为 ad + mediaType=link。
        if ("external_ad".equalsIgnoreCase(code) || "image".equalsIgnoreCase(code)) return AD;
        for (HomeContentType value : values()) {
            if (value.code.equalsIgnoreCase(code)) {
                return value;
            }
        }
        return null;
    }
}
