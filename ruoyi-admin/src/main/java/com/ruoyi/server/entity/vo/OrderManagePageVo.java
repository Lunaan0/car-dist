package com.ruoyi.server.entity.vo;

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
    /** 已取消订单只允许查看历史信息。 */
    private Boolean readOnly;
    /** 当前订单是否允许发起取消流程。 */
    private Boolean canCancel;
    private String purchaseStage;
    /** 定金原始金额，单位为分；null 表示等待后台确认。 */
    private Long depositAmountCents;
    private LocalDateTime depositPaidTime;
    private LocalDateTime contractSignedTime;
    private LocalDateTime finalPaymentPaidTime;
    private LocalDateTime orderPaidTime;
    private LocalDateTime deliveredTime;
    private Long vehicleId;
    private String vehicleInventoryStatus;
    private String vin;
    private LocalDateTime vehicleReservedTime;
    private String commissionStatus;
    private Long serviceFee;
    private String serviceFeeStatus;
    private Long totalAmount;
    private Integer contractFeeFlowVersion;
    private String contractFeeStatus;
    /** 后台订单中心隐藏标志：0 显示，1 隐藏。 */
    private String adminDeleted;
    private LocalDateTime createTime;
    private String currentDeliveryOwnerType;
    private String currentDeliveryOwnerName;
    private String currentDeliveryOwnerRemark;
}
