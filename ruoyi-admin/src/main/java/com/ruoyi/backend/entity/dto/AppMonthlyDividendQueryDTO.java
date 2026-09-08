package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.AssertTrue;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static com.ruoyi.backend.utils.AppDateRangeUtils.isValid;

/** APP 代理团队分红查询条件；日期按自然日闭区间理解。 */
@Data
public class AppMonthlyDividendQueryDTO {

    private Integer pageNum = 1;
    private Integer pageSize = 20;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate beginDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate endDate;

    @AssertTrue(message = "开始日期和结束日期必须同时传入，且查询跨度不能超过366天")
    public boolean isDateRangeValid() {
        return isValid(beginDate, endDate);
    }
}
