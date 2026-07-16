package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/** 金融部登记某一期月供回款。 */
@Data
public class FinanceRepaymentRegisterDTO {
    @NotNull(message = "还款记录不能为空")
    private Long repaymentRecordId;
    @Min(value = 0, message = "抵扣金额不能小于0")
    private Long discountCents;
    /** 以银行回单或对账数据为准，禁止从月供金额反推本金。 */
    @NotNull(message = "本期后剩余本金不能为空")
    @Min(value = 0, message = "本期后剩余本金不能小于0")
    private Long remainingPrincipalCents;
    private LocalDateTime paidTime;
    @Size(max = 255, message = "备注不能超过255个字符")
    private String remark;
}
