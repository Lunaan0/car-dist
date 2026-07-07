package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * @author Liuwl
 * @since 2026/7/1
 */

public enum PileStatus {
    AVAILABLE(0, "可用"),
    OCCUPIED(1, "占用中"),
    FAULT(2, "故障"),
    MAINTENANCE(3, "维修中");
    @JsonValue
    @EnumValue
    private final Integer code;
    private final String message;
    PileStatus(Integer code, String message) {
        this.code = code;
        this.message = message;
    }
    public Integer getCode() {
        return code;
    }
    public String getMessage() {
        return message;
    }

    public static PileStatus getByCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (PileStatus value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
