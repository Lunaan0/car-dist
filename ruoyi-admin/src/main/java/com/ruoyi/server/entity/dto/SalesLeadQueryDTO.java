package com.ruoyi.server.entity.dto;

import lombok.Data;

import java.time.LocalDate;

/** 业务员 App 线索列表查询条件。 */
@Data
public class SalesLeadQueryDTO {
    private Integer pageNum;
    private Integer pageSize;
    private String keyword;
    /** 仅查询待跟进和跟进中的活动意向客户。 */
    private Boolean activeOnly;
    private String source;
    private String leadLevel;
    private String leadStatus;
    private Long desiredCarModelId;
    /** 最近一条跟进计划状态筛选。 */
    private String latestPlanStatus;
    /** 成交订单筛选条件，仅对已成交线索生效。 */
    private String vehicleBrand;
    private LocalDate purchaseStartDate;
    private LocalDate purchaseEndDate;
    private String orderStatus;
    private String paymentType;
    /** 是否查询当前门店尚未分配负责人的线索。 */
    private Boolean unassignedOnly;
}
