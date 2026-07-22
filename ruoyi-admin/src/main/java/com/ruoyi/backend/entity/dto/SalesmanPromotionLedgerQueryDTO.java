package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/** 业务员拓客成交台账查询条件。 */
@Data
@Schema(description = "业务员拓客成交台账查询条件")
public class SalesmanPromotionLedgerQueryDTO {

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    @Schema(description = "成交开始日期，包含当天")
    private LocalDate startDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    @Schema(description = "成交结束日期，包含当天")
    private LocalDate endDate;

    @Schema(description = "意向车型名称，精确筛选")
    private String carModelName;

    @Min(value = 1, message = "页码必须大于等于 1")
    private Integer pageNum = 1;

    @Min(value = 1, message = "每页条数必须大于等于 1")
    @Max(value = 100, message = "每页条数不能超过 100")
    private Integer pageSize = 20;
}
