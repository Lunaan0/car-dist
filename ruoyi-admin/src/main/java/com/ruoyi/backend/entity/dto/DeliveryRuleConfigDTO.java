package com.ruoyi.backend.entity.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class DeliveryRuleConfigDTO {

    @NotNull(message = "车辆交付服务费独立结算总开关不能为空")
    private Boolean deliveryFeeIndependentEnabled;

    @NotNull(message = "门店独立结算开关不能为空")
    private Boolean storeIndependentEnabled;

    @NotNull(message = "门店正式员工独立结算开关不能为空")
    private Boolean storeEmployeeIndependentEnabled;

    @NotBlank(message = "结算周期不能为空")
    private String settlementCycle;

    @NotNull(message = "提现门槛不能为空")
    @Min(value = 0, message = "提现门槛不能小于0")
    private Long withdrawThresholdCents;

    @NotNull(message = "车主转介绍奖励开关不能为空")
    private Boolean ownerReferralEnabled;

    @NotNull(message = "车主转介绍下单奖励不能为空")
    @Min(value = 0, message = "车主转介绍下单奖励不能小于0")
    private Long referralOrderRewardCents;

    @NotNull(message = "车主转介绍交付奖励不能为空")
    @Min(value = 0, message = "车主转介绍交付奖励不能小于0")
    private Long referralDeliveryRewardCents;

    @NotNull(message = "推荐门店奖励不能为空")
    @Min(value = 0, message = "推荐门店奖励不能小于0")
    private Long referralStoreRewardCents;

    @Min(value = 1, message = "免费车目标台数不能小于1")
    private Integer freeCarTargetCount;

    @Min(value = 1, message = "免费车补贴上限必须大于0")
    private Long freeCarPriceLimitCents;
    /** 贷款结清资格独立规则，与免费车补贴规则完全分离。 */
    @NotNull(message = "贷款结清累计成交台数不能为空")
    @Min(value = 1, message = "贷款结清累计成交台数不能小于1")
    private Integer loanSettlementTargetCount;
    @NotNull(message = "贷款结清累计周期不能为空")
    @Min(value = 1, message = "贷款结清累计周期不能小于1个月")
    @Max(value = 120, message = "贷款结清累计周期不能超过120个月")
    private Integer loanSettlementWindowMonths;
    @NotNull(message = "贷款结清车型价格上限不能为空")
    @Min(value = 1, message = "贷款结清车型价格上限必须大于0")
    private Long loanSettlementCarPriceLimitCents;

    /** 营销主管管理奖；旧客户端未提交时由配置服务补入兼容默认值。 */
    @Min(value = 0, message = "营销主管管理奖不能小于0")
    @Max(value = 1000000000L, message = "营销主管管理奖单笔不能超过1000万元")
    private Long managerRewardCents;

    /** 业务员推荐新门店并完成合作合同后的奖励；旧客户端缺省时使用默认金额。 */
    @Min(value = 0, message = "业务员推荐门店奖励不能小于0")
    @Max(value = 1000000000L, message = "业务员推荐门店奖励单笔不能超过1000万元")
    private Long distributorStoreRewardCents;

    /** 已生效门店推荐新门店并完成合作合同后的奖励；旧客户端缺省时使用默认金额。 */
    @Min(value = 0, message = "门店推荐门店奖励不能小于0")
    @Max(value = 1000000000L, message = "门店推荐门店奖励单笔不能超过1000万元")
    private Long storeStoreRewardCents;

    /** 兼容旧版单一省级固定奖；新配置使用新增门店奖和新车奖两个分项。 */
    private Long provinceFixedRewardCents;

    @Min(value = 0, message = "省级新增有效门店固定奖不能小于0")
    @Max(value = 1000000000L, message = "省级新增有效门店固定奖单笔不能超过1000万元")
    private Long provinceNewStoreRewardCents;

    @Min(value = 0, message = "省级每台新车固定奖不能小于0")
    @Max(value = 1000000000L, message = "省级每台新车固定奖单笔不能超过1000万元")
    private Long provinceCarRewardCents;

    /** 新车固定金额分佣总开关；旧客户端缺省时按开启处理。 */
    private Boolean fixedNewCarCommissionEnabled;

    /** 固定金额规则首次启用时间，由服务端维护，客户端传值不作为业务依据。 */
    private LocalDateTime fixedNewCarCommissionEnabledFrom;

    @Min(value = 0, message = "业务员直推奖励不能小于0")
    private Long salesmanDirectRewardCents;

    @Min(value = 0, message = "门店自营奖励不能小于0")
    private Long storeDirectRewardCents;

    @Min(value = 0, message = "门店协作奖励不能小于0")
    private Long storeAssistRewardCents;

    @Min(value = 0, message = "省代单车分红不能小于0")
    private Long provinceCarDividendCents;

    @Min(value = 0, message = "市代单车分红不能小于0")
    private Long cityCarDividendCents;

    @Min(value = 0, message = "区县代单车分红不能小于0")
    private Long districtCarDividendCents;

    @Min(value = 1, message = "营销主管晋升订单数不能小于1")
    private Integer managerTargetOrderCount;

    @Min(value = 1, message = "门店里程碑订单数不能小于1")
    private Integer storeMilestoneOrderCount;

    @Min(value = 0, message = "门店里程碑奖励不能小于0")
    private Long storeMilestoneRewardCents;

    @Valid
    @NotEmpty(message = "业务分佣规则不能为空")
    @Size(min = 5, max = 5, message = "业务分佣规则必须覆盖新车、保险、配件、充电、售后五类业务")
    private List<CommissionBusinessRuleDTO> businessRules;
}
