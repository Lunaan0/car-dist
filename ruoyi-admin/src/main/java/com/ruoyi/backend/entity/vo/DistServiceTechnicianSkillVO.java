package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 后台技师技能审核信息，不包含逻辑删除等持久化控制字段。 */
@Data
public class DistServiceTechnicianSkillVO {

    private Long id;
    private String skillCode;
    private String skillName;
    private String certificateUrls;
    private String auditStatus;
    private String auditRemark;
    private LocalDateTime auditTime;
    private String serviceStatus;
}
