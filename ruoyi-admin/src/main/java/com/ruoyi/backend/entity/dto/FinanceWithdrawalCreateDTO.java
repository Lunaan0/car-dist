package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class FinanceWithdrawalCreateDTO {
    @NotNull(message = "申请人不能为空")
    private Long applicantUserId;
    @NotNull(message = "提现金额不能为空")
    @Min(value = 1, message = "提现金额必须大于0")
    private Long applyAmountCents;
    @NotEmpty(message = "提现台账不能为空")
    private List<Long> ledgerIds;
    /** App 发起时用于保证网络重试只创建一笔提现单。 */
    private String clientRequestId;
    private String remark;
}
