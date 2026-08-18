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
    private LocalDate actualFundingDate;
    private Long actualMonthlyPaymentCents;
    private Integer actualTotalPeriods;
    private LocalDate actualFirstRepaymentDate;
    /**
     * 银行还款计划中的首个应还日。
     *
     * <p>仅允许在历史金融档案确认放款且原值为空时补录。该日期不是放款日，
     * 必须由金融人员依据银行实际还款计划确认，避免将放款时间错误地作为首期扣款日。</p>
     */
    private LocalDate firstRepaymentDate;
    @Size(max = 500, message = "处理说明不能超过500个字符")
    private String remark;
}
