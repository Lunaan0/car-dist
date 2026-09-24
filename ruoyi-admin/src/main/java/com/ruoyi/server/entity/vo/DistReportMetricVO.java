package com.ruoyi.server.entity.vo;

import lombok.Data;

import java.math.BigDecimal;

/** 报表子视图通用指标，避免前端为每个 Tab 维护不同字段映射。 */
@Data
public class DistReportMetricVO {
    private String name;
    private BigDecimal value;
    private String unit;
    private Integer sort;
}
