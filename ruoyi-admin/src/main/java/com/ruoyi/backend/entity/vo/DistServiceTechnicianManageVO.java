package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

/** 后台技师管理视图，排除历史迁移标识、逻辑删除和审计写入字段。 */
@Data
public class DistServiceTechnicianManageVO {

    private Long id;
    private Long userId;
    private String name;
    private String phone;
    private String avatar;
    private Integer workYears;
    private String serviceTypes;
    private String serviceArea;
    private String skillSummary;
    private String auditStatus;
    private String auditRemark;
    private String serviceStatus;
    private BigDecimal rating;
    private Integer reviewCount;
    private Integer serviceCount;
    private Integer rescueCount;
    private Integer maintenanceCount;
    private Date createTime;
    private List<DistServiceTechnicianSkillSummaryVO> skills;
}
