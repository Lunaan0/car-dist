package com.ruoyi.server.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/**
 * 港澳台实名人工审核状态。
 *
 * <p>内地用户注册即 AUTO_VERIFIED；历史数据 NULL 一律按 AUTO_VERIFIED 处理，
 * 因此对外的规范化口径统一走 {@link #normalize(String)}。</p>
 */
@Getter
public enum RegistrationAuditStatus implements BaseEnum<String> {
    AUTO_VERIFIED("AUTO_VERIFIED", "自动核验通过"),
    PENDING("PENDING", "待人工审核"),
    APPROVED("APPROVED", "审核通过"),
    REJECTED("REJECTED", "审核驳回");

    @JsonValue
    @EnumValue
    private final String code;
    private final String message;

    RegistrationAuditStatus(String code, String message) {
        this.code = code;
        this.message = message;
    }

    /**
     * 空值归一化为 AUTO_VERIFIED；传入非法值时原样返回，交由上游拒绝，避免把脏数据放大成系统异常。
     */
    public static String normalize(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return AUTO_VERIFIED.code;
        }
        return raw.trim();
    }

    public static RegistrationAuditStatus parse(String raw) {
        String normalized = normalize(raw);
        for (RegistrationAuditStatus status : values()) {
            if (status.code.equals(normalized)) {
                return status;
            }
        }
        throw new IllegalArgumentException("未知审核状态: " + raw);
    }
}
