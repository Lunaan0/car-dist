package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/** 意向客户线索状态。 */
@Getter
public enum SalesLeadStatus implements BaseEnum<String> {
    /** 尚未转为意向客户的原始线索。 */
    LEAD("lead", "线索"),
    PENDING("pending", "待跟进"),
    FOLLOWING("following", "跟进中"),
    ORDERED("ordered", "已下单"),
    INVALID("invalid", "已失效");

    @JsonValue
    @EnumValue
    private final String code;
    private final String message;

    SalesLeadStatus(String code, String message) {
        this.code = code;
        this.message = message;
    }

    public static SalesLeadStatus fromCode(String code) {
        for (SalesLeadStatus value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
