package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class LoanBenefitPaymentConfirmDTO {
    @NotNull private Long benefitId;
    @NotNull @Min(0) private Long remainingPrincipalCents;
    @NotBlank @Size(max = 512) private String paymentProofObjectKey;
    @PastOrPresent(message = "付款时间不能晚于当前时间") private LocalDateTime paidTime;
    @Size(max = 255) private String remark;
}
