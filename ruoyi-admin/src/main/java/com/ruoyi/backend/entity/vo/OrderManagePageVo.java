package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class OrderManagePageVo {

    private Long id;
    private String orderNo;
    private Long userId;
    private Long customerUserId;
    private String customerName;
    private String customerPhone;
    private Long storeId;
    private String storeName;
    private Long handlerSysUserId;
    private Long handlerDeptId;
    private String handlerUserName;
    private String handlerDeptName;
    private String orderType;
    private String paymentType;
    private String orderStatus;
    private String purchaseStage;
    /** 定金原始金额，单位为分；null 表示等待后台确认。 */
    private Long depositAmountCents;
    private LocalDateTime depositPaidTime;
    private LocalDateTime contractSignedTime;
    private LocalDateTime finalPaymentPaidTime;
    private Long vehicleId;
    private String vehicleInventoryStatus;
    private String vin;
    private LocalDateTime vehicleReservedTime;
    private String commissionStatus;
    private Long serviceFee;
    private String serviceFeeStatus;
    private Long totalAmount;
    private LocalDateTime createTime;
    private String currentDeliveryOwnerType;
    private String currentDeliveryOwnerName;
    private String currentDeliveryOwnerRemark;
}
