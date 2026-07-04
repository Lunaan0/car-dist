package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

public enum ContractStatus {
    PENDING_SIGN("pending_sign", "待签署"),
    SIGNED("signed", "已签署"),
    CANCELLED("cancelled", "已取消");

    @EnumValue
    private final String code;
    private final String name;

    ContractStatus(String code, String name) {
        this.code = code;
        this.name = name;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public static ContractStatus getByCode(String code) {
        for (ContractStatus value : ContractStatus.values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }

    public static ContractStatus getByName(String name) {
        for (ContractStatus value : ContractStatus.values()) {
            if (value.name.equals(name)) {
                return value;
            }
        }
        return null;
    }
}
