package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 车主分佣业务员归属后台列表原始数据。 */
@Data
public class OwnerSalesmanAttributionVO {

    private Long attributionId;
    private Long ownerUserId;
    private String ownerUsername;
    private String ownerRealName;
    private String ownerPhone;
    private Boolean ownerStatus;
    private Long salesmanUserId;
    private String salesmanUsername;
    private String salesmanRealName;
    private String salesmanPhone;
    private Boolean salesmanStatus;
    private Long storeId;
    private String storeName;
    private String storeStatus;
    private String sourceType;
    private Long sourceOrderId;
    private String sourceOrderNo;
    private LocalDateTime sourceOrderTime;
    private Boolean permanent;
    private LocalDateTime boundTime;
    private LocalDateTime lastResolvedTime;
    private String updateBy;
    private String remark;
    private Long latestCarOrderId;
    private String latestCarOrderNo;
    private LocalDateTime latestCarOrderTime;
}
