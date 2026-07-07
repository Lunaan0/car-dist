package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class DistReportSeriesItemVO {

    private String name;

    private BigDecimal value;

    private Long count;

    private BigDecimal amount;

    private String note;
}
