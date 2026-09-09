package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/**
 * 实车库存状态。
 */
@Getter
public enum CarVehicleInventoryStatus implements BaseEnum<String> {
    AVAILABLE("available", "可售"),
    RESERVED("reserved", "预占中"),
    LOCKED("locked", "已锁定"),
    SOLD("sold", "已售"),
    DELIVERED("delivered", "已交付"),
    UNAVAILABLE("unavailable", "不可售");

    @JsonValue
    @EnumValue
    private final String code;

    private final String message;

    CarVehicleInventoryStatus(String code, String message) {
        this.code = code;
        this.message = message;
    }
}
