package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 后台一车一档列表行。 */
@Data
public class VehicleArchiveListItemVO {
    private Long id;
    private Long orderId;
    private String orderNo;
    private String customerName;
    private String customerPhone;
    private String paymentType;
    private String orderStatus;
    private String purchaseStage;
    private String vehicleModelName;
    private String vin;
    private int archivedCategoryCount;
    private int totalCategoryCount;
    private LocalDateTime createTime;
}
