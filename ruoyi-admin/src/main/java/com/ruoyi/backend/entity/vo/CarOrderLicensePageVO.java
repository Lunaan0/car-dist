package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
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
    /** 原始支付方式，用于控制全款归档和贷款抵押后的办结入口。 */
    private String paymentType;
    private String licenseStatus;
    private String materialStatus;
    private Long handlerSysUserId;
    private String handlerName;
    private String plateNo;
    private String ownerHandlingMode;
    private String ownerSubmittedPlateNo;
    private String ownerSelectionReviewStatus;
    private String tempPlateNo;
    private String tempPlateReviewStatus;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime expectedFinishTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime completedTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}
