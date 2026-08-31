package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * Live performance metrics aggregated from the technician's order history.
 *
 * <p>The metrics are for the current profile only and must never be copied to a
 * historical order. Completed rescue, maintenance, and accessory orders count as
 * services. Only active submitted rescue and maintenance reviews affect rating.</p>
 */
@Data
public class ServiceTechnicianPerformanceVO {

    /** Total number of completed services. */
    private Integer serviceCount;

    /** Completed rescue orders included in serviceCount. */
    private Integer rescueCount;

    /** Completed maintenance orders included in serviceCount. */
    private Integer maintenanceCount;

    /** Average score of active reviews; zero when there are no reviews. */
    private BigDecimal rating;

    /** 有效用户评价数量；与人工评分的计算权重分离，不能被人工基准伪造。 */
    private Integer reviewCount;
}
