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
    private LocalDateTime depositPaidTime;
    private LocalDateTime contractSignedTime;
    private LocalDateTime finalPaymentPaidTime;
    private String commissionStatus;
    private Long serviceFee;
    private String serviceFeeStatus;
    private Long totalAmount;
    private LocalDateTime createTime;
    private String currentDeliveryOwnerType;
    private String currentDeliveryOwnerName;
    private String currentDeliveryOwnerRemark;
}
