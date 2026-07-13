package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 牌证办理统计摘要。 */
@Data
public class CarOrderLicenseStatisticsVO {
    private Long totalCount;
    private Long pendingMaterialCount;
    private Long processingCount;
    private Long completedCount;
    private Long overdueCount;
}
