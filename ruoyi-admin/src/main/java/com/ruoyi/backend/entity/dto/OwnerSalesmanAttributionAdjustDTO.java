package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 后台人工修正普通车主的分佣业务员归属。 */
@Data
public class OwnerSalesmanAttributionAdjustDTO {

    @NotNull(message = "车主不能为空")
    private Long ownerUserId;

    @NotNull(message = "业务员不能为空")
    private Long salesmanUserId;

    @NotBlank(message = "调整原因不能为空")
    @Size(max = 500, message = "调整原因不能超过500个字符")
    private String reason;
}
