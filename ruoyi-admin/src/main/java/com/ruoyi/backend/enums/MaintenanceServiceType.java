package com.ruoyi.backend.enums;

import java.util.Arrays;

/**
 * 上门维保服务的固定业务分类。
 *
 * <p>分类与 App 技师端展示的维保技能一一对应。运营人员在维护服务项目时必须明确选择，
 * 系统只依据该选择写入派单所需的技能编码，不再从服务名称或描述中猜测业务类型。</p>
 */
public enum MaintenanceServiceType {
    MAINTENANCE_BASIC("常规保养", "MAINTENANCE_BASIC"),
    MAINTENANCE_TIRE("轮胎服务", "MAINTENANCE_TIRE"),
    MAINTENANCE_BATTERY("电气服务", "MAINTENANCE_BATTERY"),
    MAINTENANCE_DIAGNOSIS("诊断检修", "MAINTENANCE_DIAGNOSIS"),
    NEW_ENERGY_HIGH_VOLTAGE("新能源高压", "MAINTENANCE_DIAGNOSIS,SPECIAL_NEW_ENERGY_HIGH_VOLTAGE");

    private final String displayName;
    private final String requiredSkillCodes;

    MaintenanceServiceType(String displayName, String requiredSkillCodes) {
        this.displayName = displayName;
        this.requiredSkillCodes = requiredSkillCodes;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getRequiredSkillCodes() {
        return requiredSkillCodes;
    }

    public static MaintenanceServiceType fromCode(String code) {
        if (code == null) {
            return null;
        }
        return Arrays.stream(values())
            .filter(item -> item.name().equals(code.trim().toUpperCase()))
            .findFirst()
            .orElse(null);
    }
}
