package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 车源后台实车库存列表数据。 */
@Data
public class CarVehicleAdminVo {
    private Long id;
    private Long variantId;
    private String modelCode;
    private String modelName;
    private String variantName;
    private String vin;
    private String vehicleColor;
    private Long storeId;
    private String storeName;
    /** 保留枚举原始编码，供管理端表单回填和状态切换使用。 */
    private String inventoryStatus;
    private Long lockedOrderId;
    private LocalDate productionDate;
    private LocalDateTime arrivalTime;
    private LocalDateTime lockedTime;
    private LocalDateTime soldTime;
    private LocalDateTime deliveredTime;
    private String remark;
}
