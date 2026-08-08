package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** 门店财务趋势查询条件。 */
@Data
@Schema(description = "门店财务趋势查询条件")
public class AppFinanceTrendQueryDTO {

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    @Schema(description = "趋势开始日期，包含当天；与结束日期均不传时默认本月", example = "2026-08-01")
    private LocalDate startDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    @Schema(description = "趋势结束日期，包含当天；与开始日期均不传时默认今天", example = "2026-08-31")
    private LocalDate endDate;

    @AssertTrue(message = "开始日期和结束日期必须同时传入，且查询跨度不能超过 367 天")
    public boolean isDateRangeValid() {
        if (startDate == null || endDate == null) {
            return startDate == null && endDate == null;
        }
        return !startDate.isAfter(endDate)
            && ChronoUnit.DAYS.between(startDate, endDate) <= 366;
    }
}
