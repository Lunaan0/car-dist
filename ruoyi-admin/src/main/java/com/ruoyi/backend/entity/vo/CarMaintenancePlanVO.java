package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 后台车辆保养计划原始数据。 */
@Data
public class CarMaintenancePlanVO {
    private Long id;
    private Long orderId;
    private String orderNo;
    private Long vehicleId;
    private Long userId;
    private String customerName;
    private String customerPhone;
    private String modelName;
    private String variantName;
    private String vin;
    private String plateNo;
    private Integer currentMileageKm;
    private LocalDateTime mileageUpdateTime;
    private String mileageSource;
    private Integer cycleNo;
    private Integer targetMileageKm;
    private Integer customTargetMileageKm;
    private Integer remainingMileageKm;
    private String planStatus;
    private Integer maintenanceEnabled;
    private Integer maintenanceKmBefore;
    private Integer autoRemindedCycle;
    private LocalDateTime lastAutoReminderTime;
    private LocalDateTime lastManualReminderTime;
    private Integer version;
    private Long ruleId;
    private Integer ruleVersion;
    private Integer firstMaintenanceMileageKm;
    private Integer regularIntervalKm;
    private String remark;
}
