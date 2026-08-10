package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class OrderDetailVo
{
    // ===== CarOrder fields =====
    private Long id;
    private String orderNo;
    private Long userId;
    private Long customerUserId;
    private String customerName;
    private String customerPhone;
    private Long referrerUserId;
    private Long storeId;
    private String orderType;
    private String paymentType;
    private String orderStatus;
    private String commissionStatus;
    private Long serviceFee;
    private Long deliveryBeneficiaryUserId;
    private String serviceFeeStatus;
    private Long totalAmount;
    private Long depositAmountCents;
    private LocalDateTime depositPaidTime;
    private LocalDateTime finalPaymentPaidTime;
    private LocalDateTime contractSignedTime;
    private LocalDateTime orderPaidTime;
    private LocalDateTime deliveredTime;
    private String purchaseStage;
    private LocalDateTime createTime;

    // ===== CarOrderInfo fields =====
    private Long variantId;
    private Long vehicleId;
    private String vehicleColor;
    private String vin;
    private Integer warrantyYears;
    private String warrantyScope;
    private LocalDate warrantyStartDate;
    private LocalDate warrantyEndDate;
    private Long carPriceCents;
    /** 兼容历史字段，等同于 upfrontPaymentCents。 */
    private Long downPaymentCents;
    private Long vehicleDownPaymentCents;
    private Long upfrontPaymentCents;
    private Long depositCents;
    private Long remainingUpfrontCents;
    private Long loanAmountCents;
    private Long monthlyPaymentCents;
    /** 落地总价（不含贷款利息），与 calculatePrice.totalLandingCents 同义。 */
    private Long totalLandingCents;
    private Long totalCents;
    private Integer downPaymentRatio;
    private Integer loanYears;
    private Long quotedPurchaseTaxCents;
    private Long quotedInsuranceCents;
    private Long quotedLicenseFeeCents;
    private Long confirmedPurchaseTaxCents;
    private Long confirmedInsuranceCents;
    private Long confirmedLicenseFeeCents;
    private String quoteRuleVersion;
    private String insurancePlanSnapshotJson;
    private String feeAdjustmentStatus;
}
