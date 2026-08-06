package com.ruoyi.backend.entity.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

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

    /** 当前交付规则页面未维护该扩展奖励字段，缺省时由使用方按兼容默认值处理。 */
    @Min(value = 0, message = "营销主管管理奖不能小于0")
    @Max(value = 1000000000L, message = "营销主管管理奖单笔不能超过1000万元")
    private Long managerRewardCents;

    /** 当前交付规则页面未维护该扩展奖励字段，缺省时由使用方按兼容默认值处理。 */
    @Min(value = 0, message = "分销商推荐门店奖励不能小于0")
    @Max(value = 1000000000L, message = "分销商推荐门店奖励单笔不能超过1000万元")
    private Long distributorStoreRewardCents;

    /** 当前交付规则页面未维护该扩展奖励字段，缺省时由使用方按兼容默认值处理。 */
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

    @Valid
    @NotEmpty(message = "业务分佣规则不能为空")
    @Size(min = 4, max = 4, message = "业务分佣规则必须覆盖新车、配件、充电、售后四类业务")
    private List<CommissionBusinessRuleDTO> businessRules;
}
