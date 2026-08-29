package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;
import java.util.List;

/** 牌证工单详情，包含订单快照、资料台账和不可覆盖的办理时间线。 */
@Data
@EqualsAndHashCode(callSuper = true)
public class CarOrderLicenseDetailVO extends CarOrderLicensePageVO {
    private Long vehicleId;
    private String acceptanceNo;
    private String acceptanceVoucherObjectKey;
    private String ownerHandlingMode;
    private String registrationCity;
    private String ownerSubmittedPlateNo;
    private String ownerSelectionVoucherObjectKey;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime ownerSelectionSubmittedTime;
    private String ownerSelectionReviewStatus;
    private String ownerSelectionReviewRemark;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime ownerSelectionReviewedTime;
    private String selectionMode;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime selectionTime;
    private String drivingLicenseNo;
    private String drivingLicenseObjectKey;
    private String drivingLicenseReviewStatus;
    private String drivingLicenseReviewRemark;
    private String drivingLicenseReviewedBy;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime drivingLicenseReviewedTime;
    private String registrationArchiveObjectKey;
    private String registrationCertificateReviewStatus;
    private String registrationCertificateReviewRemark;
    private String registrationCertificateReviewedBy;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime registrationCertificateReviewedTime;
    private Integer formalDocumentReviewRound;
    private Long quotedPurchaseTaxCents;
    private Long quotedLicenseFeeCents;
    private Long confirmedPurchaseTaxCents;
    private Long confirmedLicenseFeeCents;
    private String feeAdjustmentStatus;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime finalPaymentPaidTime;
    /** 正式交付是登记车管所受理的独立前置条件，详情页需明确展示而不能合并成笼统错误。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime deliveredTime;
    /** 最新一轮交车资料状态；它描述确认过程，不能替代 deliveredTime 所代表的正式交付事实。 */
    private String deliveryStatus;
    private Integer deliveryRevisionNo;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime deliverySubmittedTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime deliveryRejectedTime;
    private String deliveryRejectedReason;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime archiveTime;
    private String tempPlateMode;
    private String tempPlateObjectKey;
    private String tempPlateReviewRemark;
    private String forcedDeliveryReason;
    private String formalRegistrationCertificateObjectKey;
    private String mortgageStatus;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime mortgageCompletedTime;
    private String mortgageCertificateObjectKey;
    private Boolean greenBookSubmittedToBank;
    /** 当前订单跨部门流程的下一可办理动作及明确阻塞原因。 */
    private String flowNextAction;
    private String flowBlockingReason;
    /** 当前下一动作的责任方编码，由前端转换为对应角色文案。 */
    private String flowResponsibleParty;
    private String flowTargetRoute;
    private String flowTargetTab;
    private List<String> missingFinalFeeItems;
    /** 牌证人员只读查看的交车证据，包含当前轮次和不可修改的历史轮次。 */
    private OrderDeliveryVO deliveryRecord;
    private List<CarOrderLicenseMaterialVO> materials;
    private List<CarOrderLicenseEventVO> events;
}
