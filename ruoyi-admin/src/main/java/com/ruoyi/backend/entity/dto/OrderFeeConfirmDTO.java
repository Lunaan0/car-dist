package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 车主确认其页面上实际看到的最终费用版本。 */
@Data
public class OrderFeeConfirmDTO {

    @NotNull(message = "费用版本不能为空")
    @Min(value = 0, message = "费用版本不能小于0")
    private Long feeRevision;
}
