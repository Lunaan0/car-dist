package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Data
public class FinanceSettlementCreateDTO {
    @NotEmpty(message = "结算台账不能为空")
    private List<Long> ledgerIds;
    private LocalDate periodStart;
    private LocalDate periodEnd;
    private String remark;
}
