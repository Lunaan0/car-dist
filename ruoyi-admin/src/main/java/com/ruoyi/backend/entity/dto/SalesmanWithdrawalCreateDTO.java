package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "业务员提现申请参数")
public class SalesmanWithdrawalCreateDTO {

    @NotNull(message = "提现金额不能为空")
    @Min(value = 1, message = "提现金额必须大于0")
    @Schema(description = "申请提现金额，单位分", example = "286000")
    private Long applyAmountCents;
}
