package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 牌证部门维护的新车报价上牌服务费，金额单位为分。 */
@Data
public class LicenseServiceFeeConfigDTO {

    /** 查询接口使用；false 与明确配置0元是两种不同状态。 */
    private Boolean configured;

    @NotNull(message = "上牌服务费不能为空")
    @Min(value = 0, message = "上牌服务费不能小于0")
    @Max(value = 1_000_000_000L, message = "上牌服务费不能超过1000万元")
    private Long licenseServiceFeeCents;
}
