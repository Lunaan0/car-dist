package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

public enum ContractType {
    CAR_PURCHASE("car_purchase"),
    MARKETING_MANAGER("marketing_manager"),
    STORE_COOPERATION("store_cooperation"),
    AREA_AUTHORIZATION("area_authorization"),
    /** 历史通用区域经营协议，保留给已生成的合同和后台腾讯联调。 */
    REGION_OPERATION("region_operation"),
    /** 区域代理资格申请按级别冻结不同腾讯模板，不能再共用历史通用协议。 */
    PROVINCE_OPERATION("province_operation"),
    CITY_OPERATION("city_operation"),
    DISTRICT_OPERATION("district_operation");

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

    /** 历史通用协议与三种按级别协议共享组织参与方和资格生效规则。 */
    public static boolean isRegionalOperation(ContractType type) {
        return type == REGION_OPERATION || type == PROVINCE_OPERATION
            || type == CITY_OPERATION || type == DISTRICT_OPERATION;
    }
}
