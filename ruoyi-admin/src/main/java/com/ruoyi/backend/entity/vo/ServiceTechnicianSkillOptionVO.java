package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** App 技师注册页可直接使用的标准技能选项。 */
@Data
public class ServiceTechnicianSkillOptionVO {
    private String skillCode;
    private String skillName;
    private String serviceDomain;
}
