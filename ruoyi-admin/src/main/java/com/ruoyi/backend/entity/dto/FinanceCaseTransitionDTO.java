package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

/** 金融档案状态推进请求。 */
@Data
public class FinanceCaseTransitionDTO {
    @NotNull(message = "金融档案不能为空")
    private Long financeCaseId;
    @NotBlank(message = "目标状态不能为空")
    private String targetStatus;
    private LocalDate expectedFundingDate;
    private Long fundedAmountCents;
    @Size(max = 500, message = "处理说明不能超过500个字符")
    private String remark;
}
