package com.ruoyi.backend.entity.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
public class DistEquityGrantSaveDTO {

    private Long id;

    private List<Long> targetUserIds;

    private BigDecimal equityAmount;

    private BigDecimal optionAmount;

    private BigDecimal shareQuantity;

    @JsonFormat(pattern = "yyyy-MM-dd")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate effectiveDate;

    private Integer lockMonths;

    private String payoutCondition;

    private String supplementaryRemark;

    private String remark;
}
