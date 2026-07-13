package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 牌证工作台及台账列表行。 */
@Data
public class CarOrderLicensePageVO {
    private Long id;
    private Long orderId;
    private String orderNo;
    private String customerName;
    private String customerPhone;
    private String storeName;
    private String vin;
    private String licenseStatus;
    private String materialStatus;
    private Long handlerSysUserId;
    private String handlerName;
    private String plateNo;
    private LocalDateTime expectedFinishTime;
    private LocalDateTime completedTime;
    private LocalDateTime createTime;
}
