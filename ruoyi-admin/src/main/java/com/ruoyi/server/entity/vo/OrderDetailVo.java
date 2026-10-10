package com.ruoyi.server.entity.vo;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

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
    private Long freeCarRedemptionId;
    private String orderType;
    private String paymentType;
    private String orderStatus;
    /** 订单状态中文展示文案；orderStatus 保留原始编码供业务判断和筛选。 */
    private String orderStatusName;
    /** 已取消订单只允许查看历史信息。 */
    private Boolean readOnly;
    /** 当前订单是否允许发起取消流程。 */
    private Boolean canCancel;
    private String commissionStatus;
    private Long serviceFee;
    private Long deliveryBeneficiaryUserId;
    private String serviceFeeStatus;
    private Long totalAmount;
    /** 后台订单中心隐藏标志：0 显示，1 隐藏。 */
    private String adminDeleted;
    private Long depositAmountCents;
    private LocalDateTime depositPaidTime;
    private LocalDateTime finalPaymentPaidTime;
    private LocalDateTime contractSignedTime;
    /** 当前有效购车合同及当前用户的签署进度，不包含其他参与方个人资料。 */
    private Long purchaseContractRecordId;
    private String purchaseContractStatus;
    private String purchaseContractSignatureProgressStatus;
    private String currentUserContractSignStatus;
    private String purchaseContractSignProgress;
    private LocalDateTime orderPaidTime;
    private LocalDateTime deliveredTime;
    /** 订单取消时间；仅取消订单时有值。 */
    private LocalDateTime cancelledTime;
    /** 订单取消原因，复用订单备注作为审计字段。 */
    private String cancelReason;
    private String purchaseStage;
    private LocalDateTime createTime;

    /**
     * 所有新车购车订单的当前牌证工单状态。车主购车进度中的临牌放行节点据此判断，
     * 不能复用仅免费车订单返回的 freeCarLicenseStatus。
     */
    private String licenseStatus;

    /**
     * 免费车兑换进度摘要。仅在免费车赠车订单返回，用于车主端展示兑换、核销、交付和牌证步骤；
     * 不返回 VIN、交付凭证对象键等交付敏感资料。
     */
    private String freeCarRedemptionStatus;
    private String freeCarRedemptionStatusText;
    private LocalDateTime freeCarVerifiedTime;
    private LocalDateTime freeCarDeliveredTime;
    private String freeCarLicenseStatus;
    private String freeCarLicenseStatusText;

    /**
     * 配套礼品公开字段，仅详情接口装载。分页场景保持空列表，避免逐单查询礼品记录。
     */
    private List<CarOrderGiftPublicVO> gifts = Collections.emptyList();

    // ===== CarOrderInfo fields =====
    private Long variantId;
    private Long vehicleId;
    private String vehicleInventoryStatus;
    private LocalDateTime vehicleReservedTime;
    private LocalDateTime vehicleReservationReleaseTime;
    private String vehicleReservationReleaseReason;
    /** 当前车型目录展示信息；订单列表优先使用版本图，并保留车型封面作为加载失败回退。 */
    private String brand;
    /** 车型目录业务类型名称，仅用于订单列表标题展示，不改变订单内部类型和既有办理流程。 */
    private String vehicleTypeName;
    private String vehicleImagePath;
    private String modelImagePath;
    private String vehicleColor;
    private String vin;
    private Integer warrantyYears;
    private String warrantyScope;
    private LocalDate warrantyStartDate;
    private LocalDate warrantyEndDate;
    private Long carPriceCents;
    private Long packageAdjustmentCents;
    private Long baseVehiclePriceCents;
    private Long freeCarSubsidyCapCents;
    private Long freeCarSubsidyAppliedCents;
    private Long freeCarVehicleSelfPayCents;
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
    /** 客户应付服务费，单位分；不等同于员工交付费 serviceFee。 */
    private Long customerServiceFeeCents;
    /** 客户应付 GPS 费，单位分。 */
    private Long gpsFeeCents;
    private String quoteRuleVersion;
    private String insurancePlanSnapshotJson;
    private String feeAdjustmentStatus;
    private Long feeRevision;
    private Integer contractFeeFlowVersion;
    private Long contractFeeRevision;
    private String contractFeeStatus;
    private Long contractCustomerServiceFeeCents;
    private Long contractGpsFeeCents;
    private Long contractPurchaseTaxCents;
    private Long contractInsuranceCents;
    private Long contractLicenseFeeCents;
    private Long contractFeeConfirmedBy;
    private LocalDateTime contractFeeConfirmedTime;
    private Long backendFeeConfirmedBy;
    private LocalDateTime backendFeeConfirmedTime;

    /** 服务端计算的下一业务动作，前端不得再从多个状态字段自行猜测入口。 */
    private String flowNextAction;
    private String flowBlockingReason;
    /** 当前下一动作的责任方编码，由前端转换为对应角色文案。 */
    private String flowResponsibleParty;
    private String flowTargetRoute;
    private String flowTargetTab;
    private List<String> missingFinalFeeItems = Collections.emptyList();
}
