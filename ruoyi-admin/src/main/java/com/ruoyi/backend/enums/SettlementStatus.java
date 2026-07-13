package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/**
 * @author Liuwl
 * @since 2026/7/4
 */
@Getter
public enum SettlementStatus implements BaseEnum<String> {
    UNSETTLED("unsettled", "未结算"),
    SETTLED("settled", "已结算");

    /**
     * 数据库中历史数据和前端展示口径均使用小写编码。
     * 加上 @EnumValue 后，MyBatis-Plus 会按 code 而不是枚举名读写，
     * 避免数据库中的 unsettled/settled 被普通 EnumTypeHandler 当成枚举名解析失败。
     */
    @JsonValue
    @EnumValue
    private final String code;

    private final String message;

    SettlementStatus(String code, String message) {
        this.code = code;
        this.message = message;
    }

    public static SettlementStatus fromCode(String code) {
        if (code == null) {
            return null;
        }
        String normalizedCode = code.trim();
        for (SettlementStatus status : values()) {
            if (status.code.equalsIgnoreCase(normalizedCode) || status.name().equalsIgnoreCase(normalizedCode)) {
                return status;
            }
        }
        return null;
    }
}
