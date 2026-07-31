package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 技师列表中的技能摘要，不携带证明材料和审核意见。 */
@Data
public class DistServiceTechnicianSkillSummaryVO {
    private Long id;
    private String skillCode;
    private String skillName;
    private String auditStatus;
    private String serviceStatus;
}
