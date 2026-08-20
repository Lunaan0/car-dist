package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 仅供财务维护的新车固定分佣参数，金额统一为分。 */
@Data
public class FixedNewCarCommissionRuleDTO {

    /** 订单创建时同时冻结开关，避免后续停用规则影响已经创建的订单。 */
    @NotNull(message = "新车固定分佣开关不能为空")
    private Boolean fixedNewCarCommissionEnabled;

    @NotNull(message = "业务员直推奖励不能为空") @Min(0) @Max(1000000000L)
    private Long salesmanDirectRewardCents;
    @NotNull(message = "门店自营奖励不能为空") @Min(0) @Max(1000000000L)
    private Long storeDirectRewardCents;
    @NotNull(message = "门店协作奖励不能为空") @Min(0) @Max(1000000000L)
    private Long storeAssistRewardCents;
    @NotNull(message = "主管管理奖不能为空") @Min(0) @Max(1000000000L)
    private Long managerRewardCents;
    @NotNull(message = "省代分红不能为空") @Min(0) @Max(1000000000L)
    private Long provinceCarDividendCents;
    @NotNull(message = "市代分红不能为空") @Min(0) @Max(1000000000L)
    private Long cityCarDividendCents;
    @NotNull(message = "区县代分红不能为空") @Min(0) @Max(1000000000L)
    private Long districtCarDividendCents;
    @NotNull(message = "营销主管资格订单数不能为空") @Min(1) @Max(1000000)
    private Integer managerTargetOrderCount;
    private String ruleVersion;
}
