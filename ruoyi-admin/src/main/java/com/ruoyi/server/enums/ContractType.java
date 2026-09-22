package com.ruoyi.server.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

public enum ContractType {
    CAR_PURCHASE("car_purchase"),
    /** 购车合同签署完成后单独发起；签完才开放车主推广及转介绍收益。 */
    DISTRIBUTOR_AUTHORIZATION("distributor_authorization"),
    MARKETING_MANAGER("marketing_manager"),
    STORE_COOPERATION("store_cooperation"),
    /** 已停止为新业务创建，仅保留历史合同和区域资格审计。 */
    AREA_AUTHORIZATION("area_authorization"),
    /** 已停止为新业务创建，保留给已生成的通用区域经营协议。 */
    REGION_OPERATION("region_operation"),
    /** 区域代理资格申请按级别冻结不同企宗模板，不能再共用历史通用协议。 */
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
