package com.ruoyi.backend.entity.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
public class DistEquityGrantSaveDTO {

    private Long id;

    private List<Long> targetUserIds;

    @PositiveOrZero(message = "股权额度不能小于0")
    private BigDecimal equityAmount;

    @PositiveOrZero(message = "期权额度不能小于0")
    private BigDecimal optionAmount;

    @PositiveOrZero(message = "赠送份额不能小于0")
    private BigDecimal shareQuantity;

    @NotNull(message = "生效日期不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate effectiveDate;

    @Min(value = 0, message = "锁定月数不能小于0")
    private Integer lockMonths;

    private String payoutCondition;

    private String supplementaryRemark;

    private String remark;
}
