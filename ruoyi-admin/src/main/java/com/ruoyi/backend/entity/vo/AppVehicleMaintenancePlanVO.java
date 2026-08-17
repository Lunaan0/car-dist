package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/** 车主查看的单车保养计划原始数据。 */
@Data
@Schema(description = "车主车辆保养计划")
public class AppVehicleMaintenancePlanVO {
    private Long planId;
    private Long orderId;
    private Long vehicleId;
    private String modelName;
    private String variantName;
    private String vin;
    private String plateNo;
    private Integer currentMileageKm;
    private LocalDateTime mileageUpdateTime;
    private String mileageSource;
    private Integer cycleNo;
    private Integer targetMileageKm;
    private Integer remainingMileageKm;
    private String planStatus;
    private Integer reminderEnabled;
    private Integer reminderThresholdKm;
    private LocalDateTime lastReminderTime;
}
