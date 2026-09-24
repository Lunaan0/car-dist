package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.io.Serializable;

import com.ruoyi.server.enums.CarOrderCurrentStep;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 新车订单算价信息
 * </p>
 *
 * @author author
 * @since 2026-07-04
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("car_order_info")
public class CarOrderInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 关联dist_order.id
     */
    @TableId(value = "order_id", type = IdType.AUTO)
    private Long orderId;

    /**
     * 车型配置版本ID
     */
    private Long variantId;

    /** 下单时选择的销售套餐ID。 */
    private Long packageId;

    /** 套餐名称快照。 */
    private String packageName;

    /** 套餐金额调整快照，单位分。 */
    private Long packageAdjustmentCents;

    /** 裸车配置成交价快照（不含套餐调整），单位分。 */
    private Long baseVehiclePriceCents;

    /** 核销时冻结的免费车补贴上限，单位分。 */
    private Long freeCarSubsidyCapCents;

    /** 本订单实际使用的补贴金额，单位分；它是抵扣事实而不是用户付款。 */
    private Long freeCarSubsidyAppliedCents;

    /** 车辆及套餐在补贴抵扣后的用户自付金额，单位分。 */
    private Long freeCarVehicleSelfPayCents;

    /** 套餐内容快照，JSON 字符串数组。 */
    private String packageContent;

    /**
     * 锁定实车ID，关联 car_vehicle.id；未分配实车时为空
     */
    private Long vehicleId;

    /**
     * 车辆颜色
     */
    private String vehicleColor;

    /**
     * 车辆VIN码
     */
    private String vin;

    /** 下单时从车型配置复制的整车质保年限；0 表示无整车质保。 */
    private Integer warrantyYears;

    /** 下单时从车型配置复制的整车质保范围，避免车型规则调整影响历史订单。 */
    private String warrantyScope;

    /** 实际确认交付日期，也是质保起算日期；未交付订单为空。 */
    private LocalDate warrantyStartDate;

    /** 按质保起算日期和质保年限计算的到期日期；未交付或无质保时为空。 */
    private LocalDate warrantyEndDate;

    /**
     * 购车日期
     */
    private LocalDate purchaseDate;

    /**
     * 当前行驶里程(km)
     */
    private Integer mileageKm;

    /**
     * 里程更新时间
     */
    private LocalDateTime mileageUpdateTime;

    /**
     * 里程来源:user-用户录入,store-门店录入,maintenance-保养记录,iot-车机同步
     */
    private String mileageSource;

    /**
     * 保险到期日期
     */
    private LocalDate insuranceExpireDate;

    /**
     * 车辆售价（分）
     */
    private Long carPriceCents;

    /** 下单时由车型版本冻结的直接成本；财务调整记录在利润项中，不回写模板。 */
    private Long vehicleCostCents;
    private Long licenseCostCents;
    private Long gpsCostCents;
    private Long customerServiceCostCents;
    private Long insuranceCostCents;

    /** 五项直接成本是否完整；缺失时保持 false，不能用 0 伪造利润。 */
    private Boolean costSnapshotComplete;

    /** 企业实际承担的订单税费；购置税作为代收代缴项目单列，暂不写入这里。 */
    private Long orderTaxCents;

    /** 兼容历史字段：购车需自付合计（分）。 */
    private Long downPaymentCents;

    /** 车辆首付金额（分），仅按裸车成交价乘首付比例计算。 */
    private Long vehicleDownPaymentCents;

    /** 购车需自付合计（分）；按揭为车辆首付加落地费用，全款为落地总价。 */
    private Long upfrontPaymentCents;

    /**
     * 贷款金额（分）
     */
    private Long loanAmountCents;

    /**
     * 月供金额（分）
     */
    private Long monthlyPaymentCents;

    /**
     * 落地总价（分）
     */
    private Long totalCents;

    /**
     * 首付比例(%)
     */
    private Integer downPaymentRatio;

    /**
     * 贷款年限
     */
    private Integer loanYears;

    /**
     * 当前所在步骤(0=在线下单,1=资料审核,2=金融办理,3=保险录入,4=上牌审核,5=放款审批,6=车辆整备,7=到店验车,8=尾款结算,9=提车归档)
     */
    private CarOrderCurrentStep currentStep;

    /**
     * 预计还需完成天数
     */
    private Integer estimatedFinishDays;

    /**
     * 当前跟进人ID(dist_user.id)
     */
    private Long followerId;

    /**
     * 当前跟进人姓名
     */
    private String followerName;

    /**
     * 创建时间
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 下次月供还款日期(如2026-06-28),全款购车则为NULL
     */
    private LocalDate nextPaymentDate;

    /**
     * 保养剩余公里数(如320),NULL或0表示无需提示
     */
    private Integer maintenanceRemainingKm;

    /**
     * 车险剩余天数(如28),负数表示已过期,NULL表示未录入
     */
    private Integer insuranceExpireDays;
    /**
     * 已还期数
     */
    private Integer paidPeriods;

    /**
     * 剩余待还本金（单位：分）
     */
    private Long remainingPrincipalCents;

    /**
     * 最近一次还款日期
     */
    private LocalDate lastPaymentDate;

    /**
     * 贷款银行/金融机构
     */
    private String repaymentBank;

    /**
     * 还款状态：repaying-还款中，settled-已结清，overdue-逾期
     */
    private String repaymentStatus;

    /** 下单时的购置税、保险和上牌费报价快照，金额单位均为分。 */
    private Long quotedPurchaseTaxCents;
    private Long quotedInsuranceCents;
    private Long quotedLicenseFeeCents;

    /** 各部门办理完成后登记的实际落地费用，金额单位均为分。 */
    private Long confirmedPurchaseTaxCents;
    private Long confirmedInsuranceCents;
    private Long confirmedLicenseFeeCents;

    /** 客户应付服务费，单位分；与 car_order.service_fee 员工交付收益完全独立。 */
    private Long customerServiceFeeCents;

    /** 客户应付 GPS 费用，单位分，不参与员工收益或分佣。 */
    private Long gpsFeeCents;

    /** 报价规则版本，用于解释历史订单金额口径。 */
    private String quoteRuleVersion;

    /** 车主下单时选择的三者险、座位险和附加险编码 JSON。 */
    private String insurancePlanSnapshotJson;

    /** 费用状态：collecting/backend_confirmation_required/owner_confirmation_required/confirmed。 */
    private String feeAdjustmentStatus;

    /** 五项客户应付费用的乐观锁版本；员工交付费变化不会递增该版本。 */
    private Long feeRevision;

    /** 1 为历史订单旧流程；2 为领取录价、车主签前确认的新流程。 */
    private Integer contractFeeFlowVersion;
    private Long contractFeeRevision;
    /** pending_claim/owner_confirmation_required/confirmed。 */
    private String contractFeeStatus;
    /** 五项签约报价独立于下单试算和签后实额，合同只读取这里的已确认版本。 */
    private Long contractCustomerServiceFeeCents;
    private Long contractGpsFeeCents;
    private Long contractPurchaseTaxCents;
    private Long contractInsuranceCents;
    private Long contractLicenseFeeCents;
    private Long contractFeeConfirmedBy;
    private LocalDateTime contractFeeConfirmedTime;

    /** 最近一次后台确认五项客户应付费用的后台用户ID。 */
    private Long backendFeeConfirmedBy;

    /** 最近一次后台确认五项客户应付费用的时间。 */
    private LocalDateTime backendFeeConfirmedTime;


}
