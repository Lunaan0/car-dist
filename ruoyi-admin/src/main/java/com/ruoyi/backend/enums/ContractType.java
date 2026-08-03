package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

public enum ContractType {
    CAR_PURCHASE("car_purchase"),
    MARKETING_MANAGER("marketing_manager"),
    STORE_COOPERATION("store_cooperation"),
    AREA_AUTHORIZATION("area_authorization"),
    REGION_OPERATION("region_operation");

    @EnumValue
    private final String value;

    ContractType(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    public static ContractType getByValue(String value) {
        for (ContractType item : ContractType.values()) {
            if (item.getValue().equals(value)) {
                return item;
            }
        }
        return null;
    }

    public static boolean isValid(String value) {
        return getByValue(value) != null;
    }
}
