package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/** 客户跟进计划状态。 */
@Getter
public enum SalesLeadPlanStatus implements BaseEnum<String> {
    PENDING("pending", "待执行"),
    COMPLETED("completed", "已完成"),
    CANCELLED("cancelled", "已取消"),
    OVERDUE("overdue", "已逾期");

    @JsonValue
    @EnumValue
    private final String code;
    private final String message;

    SalesLeadPlanStatus(String code, String message) {
        this.code = code;
        this.message = message;
    }

    public static SalesLeadPlanStatus fromCode(String code) {
        for (SalesLeadPlanStatus value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
