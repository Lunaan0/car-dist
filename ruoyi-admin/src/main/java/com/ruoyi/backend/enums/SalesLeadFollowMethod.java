package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/** 客户跟进方式。 */
@Getter
public enum SalesLeadFollowMethod implements BaseEnum<String> {
    PHONE("phone", "电话"),
    WECHAT("wechat", "微信"),
    VISIT("visit", "到店"),
    SMS("sms", "短信"),
    OTHER("other", "其他");

    @JsonValue
    @EnumValue
    private final String code;
    private final String message;

    SalesLeadFollowMethod(String code, String message) {
        this.code = code;
        this.message = message;
    }

    public static SalesLeadFollowMethod fromCode(String code) {
        for (SalesLeadFollowMethod value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
