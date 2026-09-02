package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

/** 后台维保服务目录视图，不返回逻辑删除和写入审计字段。 */
@Data
public class DistMaintenanceServiceManageVO {
    private Long id;
    private String serviceName;
    private String serviceDesc;
    private String serviceType;
    private String requiredSkillCodes;
    private BigDecimal price;
    private BigDecimal cost;
    private Integer estimatedDuration;
    private Integer sortOrder;
    private String status;
    private String remark;
    private Date createTime;
}
