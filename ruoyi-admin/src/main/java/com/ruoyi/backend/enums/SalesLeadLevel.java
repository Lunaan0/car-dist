package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/** 意向客户线索等级。 */
@Getter
public enum SalesLeadLevel implements BaseEnum<String> {
    A("A", "高意向"),
    B("B", "中意向"),
    C("C", "普通意向");

    @JsonValue
    @EnumValue
    private final String code;
    private final String message;

    SalesLeadLevel(String code, String message) {
        this.code = code;
        this.message = message;
    }

    public static SalesLeadLevel fromCode(String code) {
        for (SalesLeadLevel value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
