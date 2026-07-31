package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDate;
import java.util.Date;

/** 理赔动态管理视图，隐藏经办系统账号主键。 */
@Data
public class InsuranceClaimVO {
    private Long id;
    private Long policyId;
    private LocalDate eventDate;
    private String eventStatus;
    private String eventContent;
    private String extraJson;
    private String remark;
    private Date createTime;
}
