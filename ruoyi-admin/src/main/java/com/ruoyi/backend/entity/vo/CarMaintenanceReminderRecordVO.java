package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 后台保养提醒记录，合并业务事件与各消息渠道的原始发送结果。 */
@Data
public class CarMaintenanceReminderRecordVO {
    private Long eventId;
    private Long planId;
    private Long orderId;
    private Long vehicleId;
    private Integer cycleNo;
    private String eventType;
    private String requestId;
    private Integer currentMileageKm;
    private Integer targetMileageKm;
    private String reason;
    private String operatorName;
    private LocalDateTime eventTime;
    private String customerName;
    private String customerPhone;
    private String modelName;
    private String variantName;
    private String vin;
    private String plateNo;
    private String outId;
    private String dispatchStatus;
    private Boolean appPushAttempted;
    private Boolean appPushSuccess;
    private String appPushTitle;
    private String appPushMessage;
    private Boolean smsAttempted;
    private Boolean smsSuccess;
    private String smsMessage;
    private Boolean wechatAttempted;
    private Boolean wechatSuccess;
    private String wechatMessage;
    private LocalDateTime dispatchCreateTime;
    private LocalDateTime dispatchUpdateTime;
}
