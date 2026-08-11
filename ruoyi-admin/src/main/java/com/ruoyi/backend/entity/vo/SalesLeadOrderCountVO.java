package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 线索列表批量回填的订单聚合结果。 */
@Data
public class SalesLeadOrderCountVO {
    private Long leadId;
    private Integer orderCount;
    private LocalDateTime latestOrderAt;
}
