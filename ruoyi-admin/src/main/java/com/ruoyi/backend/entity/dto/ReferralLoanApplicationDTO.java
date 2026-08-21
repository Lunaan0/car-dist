package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 车主选择贷款车辆后提交推荐权益申请。 */
@Data
public class ReferralLoanApplicationDTO {
    @NotNull(message = "请选择贷款车辆")
    private Long loanOrderId;
}
