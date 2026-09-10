package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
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
    private Long reservedOrderId;
    /** 预占订单的业务编号，供后台按订单编号核对订单详情；与内部订单 ID 同时保留。 */
    private String reservedOrderNo;
    private LocalDateTime reservedTime;
    private Long lockedOrderId;
    /** 锁定订单的业务编号，供后台按订单编号核对订单详情；与内部订单 ID 同时保留。 */
    private String lockedOrderNo;
    private LocalDate productionDate;

    /** 与管理端编辑请求使用同一格式，确保回显值可直接再次保存。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime arrivalTime;
    private LocalDateTime lockedTime;
    private LocalDateTime reservationReleaseTime;
    private String reservationReleaseReason;
    private LocalDateTime soldTime;
    private LocalDateTime deliveredTime;
    private String remark;
}
