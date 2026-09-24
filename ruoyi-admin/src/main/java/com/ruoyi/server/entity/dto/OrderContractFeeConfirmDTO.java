package com.ruoyi.server.entity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 车主确认自己看到的签约报价版本。 */
@Data
public class OrderContractFeeConfirmDTO {
    @NotNull(message = "签约报价版本不能为空")
    @Min(value = 0, message = "签约报价版本不合法")
    private Long contractFeeRevision;
}
