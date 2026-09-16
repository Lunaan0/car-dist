package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

public enum ContractBizType {
    CAR_ORDER("car_order"),
    DIST_USER_ROLE("dist_user_role"),
    DIST_STORE("dist_store"),
    /** 门店区域公司资格申请；合同签署人是申请门店，生效对象是申请绑定的代理账号。 */
    REGION_PROMOTION_APPLICATION("region_promotion_application"),
    /** 仅用于腾讯测试账号联调，不触发任何正式业务生效动作。 */
    TEST_ELECTRONIC_SIGN("test_electronic_sign");

    @EnumValue
    private final String value;

    ContractBizType(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    public static ContractBizType getByValue(String value) {
        for (ContractBizType item : ContractBizType.values()) {
            if (item.getValue().equals(value)) {
                return item;
            }
        }
        return null;
    }

    public static ContractBizType getByName(String name) {
        for (ContractBizType item : ContractBizType.values()) {
            if (item.name().equals(name)) {
                return item;
            }
        }
        return null;
    }

    public static String getValueByName(String name) {
        ContractBizType item = getByName(name);
        return item != null ? item.getValue() : null;
    }
}
