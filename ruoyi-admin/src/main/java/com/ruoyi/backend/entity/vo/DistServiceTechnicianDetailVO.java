package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

/** 技师详情视图；证明材料仅由详情接口按权限返回，不随分页列表批量下发。 */
@Data
public class DistServiceTechnicianDetailVO {
    private Long id;
    private Long userId;
    private String name;
    private String phone;
    private String avatar;
    private Integer workYears;
    private String serviceTypes;
    private String serviceArea;
    private String skillSummary;
    private String certificateUrls;
    private String auditStatus;
    private String auditRemark;
    private String serviceStatus;
    private BigDecimal rating;
    private Integer reviewCount;
    private DistServiceTechnicianRatingLogVO latestRatingAdjustment;
    private Integer serviceCount;
    private Integer rescueCount;
    private Integer maintenanceCount;
    private Date createTime;
    private List<DistServiceTechnicianSkillVO> skills;
}
