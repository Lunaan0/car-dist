package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

@Data
public class LoanSettlementQuoteDTO {
    @NotNull private Long settlementCaseId;
    @NotNull @Min(1) private Long bankQuoteCents;
    @NotNull private LocalDate quoteExpiryDate;
}
