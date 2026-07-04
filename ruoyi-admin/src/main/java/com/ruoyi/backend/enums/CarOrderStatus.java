package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/**
 * @author Liuwl
 * @since 2026/7/4
 */
@Getter
public enum CarOrderStatus implements BaseEnum<String>{
    PENDING("pending", "待处理"),
    PROCESSING("processing", "处理中"),
    COMPLETED("completed", "已完成"),
    CANCELED("canceled", "已取消"),
    SKIPPED("skipped", "跳过");

    @JsonValue
    @EnumValue
    private final String code;
    private final String message;
    CarOrderStatus(String code, String message) {
        this.code = code;
        this.message = message;
    }
}
