package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/** 意向客户线索来源。 */
@Getter
public enum SalesLeadSource implements BaseEnum<String> {
    MANUAL("manual", "业务员手工补录"),
    STORE_INTEREST("store_interest", "客户选择门店"),
    ORDER("order", "客户下单");

    @JsonValue
    @EnumValue
    private final String code;
    private final String message;

    SalesLeadSource(String code, String message) {
        this.code = code;
        this.message = message;
    }

    public static SalesLeadSource fromCode(String code) {
        for (SalesLeadSource value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
