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
    /** 订单状态中文展示文案；orderStatus 保留原始编码供筛选和兼容旧客户端。 */
    private String orderStatusName;
    private String purchaseStage;
    private String vehicleModelName;
    private String vin;
    private int archivedCategoryCount;
    private int totalCategoryCount;
    private LocalDateTime createTime;
}
