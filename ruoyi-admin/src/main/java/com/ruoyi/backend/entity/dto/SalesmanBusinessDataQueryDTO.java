package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** 业务员营业数据查询条件。 */
@Data
@Schema(description = "业务员营业数据查询条件")
public class SalesmanBusinessDataQueryDTO {

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    @Schema(description = "统计开始日期，包含当天；汇总接口与结束日期都不传时默认当天，明细接口都不传时默认最近一年", example = "2026-07-01")
    private LocalDate startDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    @Schema(description = "统计结束日期，包含当天；汇总接口与开始日期都不传时默认当天，明细接口都不传时默认今天", example = "2026-07-31")
    private LocalDate endDate;

    @Min(value = 1, message = "页码必须大于等于 1")
    @Max(value = 100000, message = "页码不能超过 100000")
    @Schema(description = "明细页码，默认 1", example = "1")
    private Integer pageNum = 1;

    @Min(value = 1, message = "每页条数必须大于等于 1")
    @Max(value = 100, message = "每页条数不能超过 100")
    @Schema(description = "明细每页条数，默认 20，最大 100", example = "20")
    private Integer pageSize = 20;

    @Schema(description = "明细业务类型筛选，可选 new_car、accessory、customer_referral、charging 或 after_sale")
    private String businessType;

    @Schema(description = "明细收益状态筛选，可选 pending、available 或 settled；pending 同时包含 settling，settled 同时包含提现中和已提现")
    private String ledgerStatus;

    @AssertTrue(message = "开始日期和结束日期必须同时传入，且查询跨度不能超过 367 天")
    public boolean isDateRangeValid() {
        // 首页“今日数据”不传日期；只有进入详情并选择区间时才传两个日期，禁止半区间造成统计口径不明确。
        if (startDate == null || endDate == null) {
            return startDate == null && endDate == null;
        }
        // 营业数据支持按天回溯，但不接受无限范围查询，避免聚合扫描跨越过多历史订单。
        return !startDate.isAfter(endDate)
            && ChronoUnit.DAYS.between(startDate, endDate) <= 366;
    }
}
