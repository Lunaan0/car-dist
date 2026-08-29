package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 车主侧牌证办理信息，仅返回车主可见和可操作的数据。 */
@Data
public class OwnerLicenseApplicationVO {
    private Long licenseId;
    private Long orderId;
    private String paymentType;
    private String licenseStatus;
    private String materialStatus;
    private String ownerHandlingMode;
    private String registrationCity;
    private String tempPlateMode;
    private String tempPlateNo;
    private Boolean tempPlateUploaded;
    private String tempPlateReviewStatus;
    private String tempPlateReviewRemark;
    private String ownerSubmittedPlateNo;
    private LocalDateTime ownerSelectionSubmittedTime;
    private String ownerSelectionReviewStatus;
    private String ownerSelectionReviewRemark;
    private String finalPlateNo;
    private String drivingLicenseNo;
    private Boolean drivingLicenseUploaded;
    private String drivingLicenseReviewStatus;
    private String drivingLicenseReviewRemark;
    private Boolean registrationArchiveUploaded;
    private Boolean registrationCertificateUploaded;
    private String registrationCertificateReviewStatus;
    private String registrationCertificateReviewRemark;
    private Integer formalDocumentReviewRound;
    private String materialRemark;
}
