package com.ruoyi.server.enums;

import java.util.Arrays;

/**
 * 服务技师可申报的标准技能。
 *
 * <p>订单匹配使用稳定的技能编码而不是服务名称或自由文本，服务名称调整不会改变已审核技师的接单资格。
 * 每一个技能均要求上传对应证明材料，并由后台单独审核。申请分组也在此处维护，避免 App 重复维护技能编码映射。</p>
 */
public enum ServiceTechnicianSkill {
    RESCUE_JUMP_START("RESCUE", "道路救援-搭电", "RESCUE_BASIC", "道路救援 - 基础救援"),
    RESCUE_TIRE_CHANGE("RESCUE", "道路救援-换备胎", "RESCUE_BASIC", "道路救援 - 基础救援"),
    RESCUE_TIRE_REPAIR("RESCUE", "道路救援-补胎", "RESCUE_BASIC", "道路救援 - 基础救援"),
    RESCUE_FUEL_DELIVERY("RESCUE", "道路救援-送燃油", "RESCUE_BASIC", "道路救援 - 基础救援"),
    RESCUE_BASIC_DIAGNOSIS("RESCUE", "道路救援-简单故障排查", "RESCUE_BASIC", "道路救援 - 基础救援"),
    RESCUE_TOWING("RESCUE", "道路救援-拖车与困境救援", "RESCUE_TOWING", "道路救援 - 拖车/困境救援"),
    RESCUE_ACCIDENT_SCENE("RESCUE", "道路救援-事故现场处置", "RESCUE_TOWING", "道路救援 - 拖车/困境救援"),
    MAINTENANCE_BASIC("MAINTENANCE", "上门维保-常规保养", "MAINTENANCE_BASIC", "上门维保 - 常规保养"),
    MAINTENANCE_TIRE("MAINTENANCE", "上门维保-轮胎服务", "MAINTENANCE_TIRE", "上门维保 - 轮胎服务"),
    MAINTENANCE_BATTERY("MAINTENANCE", "上门维保-电气服务", "MAINTENANCE_BATTERY", "上门维保 - 电气服务"),
    MAINTENANCE_DIAGNOSIS("MAINTENANCE", "上门维保-诊断检修", "MAINTENANCE_DIAGNOSIS", "上门维保 - 诊断检修"),
    SPECIAL_NEW_ENERGY_HIGH_VOLTAGE("SPECIAL", "专项能力-新能源高压与充电系统", "SPECIAL_CAPABILITY", "专项能力"),
    SPECIAL_TOW_EQUIPMENT("SPECIAL", "专项能力-拖车车辆及装备操作", "SPECIAL_CAPABILITY", "专项能力");

    private final String serviceDomain;
    private final String skillName;
    private final String applicationTypeCode;
    private final String applicationTypeName;

    ServiceTechnicianSkill(String serviceDomain, String skillName, String applicationTypeCode,
                           String applicationTypeName) {
        this.serviceDomain = serviceDomain;
        this.skillName = skillName;
        this.applicationTypeCode = applicationTypeCode;
        this.applicationTypeName = applicationTypeName;
    }

    public String getServiceDomain() {
        return serviceDomain;
    }

    public String getSkillName() {
        return skillName;
    }

    public String getApplicationTypeCode() {
        return applicationTypeCode;
    }

    public String getApplicationTypeName() {
        return applicationTypeName;
    }

    public static ServiceTechnicianSkill fromCode(String code) {
        if (code == null) {
            return null;
        }
        return Arrays.stream(values()).filter(item -> item.name().equals(code.trim().toUpperCase())).findFirst().orElse(null);
    }
}
