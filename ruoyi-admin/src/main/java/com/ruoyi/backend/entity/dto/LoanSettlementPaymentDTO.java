package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class LoanSettlementPaymentDTO {
    @NotNull private Long settlementCaseId;
    @NotNull @Min(1) private Long actualPayoffCents;
    @NotBlank @Size(max = 512) private String paymentProofObjectKey;
    @PastOrPresent(message = "付款时间不能晚于当前时间") private LocalDateTime paidTime;
}
