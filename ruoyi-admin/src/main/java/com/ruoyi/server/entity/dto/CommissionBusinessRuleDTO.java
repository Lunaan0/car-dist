package com.ruoyi.server.entity.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class CommissionBusinessRuleDTO {

    @NotBlank(message = "业务类型不能为空")
    private String businessType;

    @NotBlank(message = "业务名称不能为空")
    private String businessName;

    @NotNull(message = "业务规则启用状态不能为空")
    private Boolean enabled;

    /**
     * 本轮分佣规则的启用时间。
     *
     * <p>该时间由后台保存规则时维护，前端传入值不会作为业务依据。首次启用或关闭后重新启用时
     * 记录当前时间；保持启用状态修改比例时沿用原值。财务补偿扫描据此排除启用前创建的历史订单，
     * 避免打开开关后对存量已完成订单追溯发佣。</p>
     */
    private LocalDateTime enabledFrom;

    /**
     * 车辆销售订单创建时给予业务员的固定奖励，单位为分。
     *
     * <p>配置键仍为 {@code new_car}；新车和二手车共用此规则。奖励金额会在订单创建时写入财务台账快照，
     * 后续修改规则不会影响已下单订单的取消冲正金额。</p>
     */
    @Min(value = 0, message = "下单业务员奖励不能小于0")
    private Long salesmanOrderRewardCents;

    @Valid
    @NotNull(message = "层级分佣比例不能为空")
    private CommissionLevelRateDTO levelRates;
}
