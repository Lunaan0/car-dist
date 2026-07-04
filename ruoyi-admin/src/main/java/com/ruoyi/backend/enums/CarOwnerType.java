package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

@Getter
public enum CarOwnerType implements BaseEnum<String> {
    GOOD_CREDIT_DELIVERED("good_credit_delivered", "好征信-提车"),
    BAD_CREDIT_PENDING("bad_credit_pending", "差征信-未提"),
    PURE_PROMOTION("pure_promotion", "纯推广");

    @JsonValue
    @EnumValue
    private final String code;
    private final String message;

    CarOwnerType(String code, String message) {
        this.code = code;
        this.message = message;
    }
}
