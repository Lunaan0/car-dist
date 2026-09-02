package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

/** 后台道路救援服务目录视图，不返回逻辑删除和写入审计字段。 */
@Data
public class DistRescueServiceManageVO {
    private Long id;
    private String serviceName;
    private String icon;
    private BigDecimal startPrice;
    private BigDecimal unitPrice;
    private BigDecimal startCost;
    private BigDecimal unitCost;
    private String serviceDesc;
    private String requiredSkillCodes;
    private Integer sortOrder;
    private String status;
    private String remark;
    private Date createTime;
}
