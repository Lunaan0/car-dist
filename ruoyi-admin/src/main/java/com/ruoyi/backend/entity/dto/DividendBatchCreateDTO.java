package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Data
public class DividendBatchCreateDTO {
    /** 待封账自然月的第一天，例如 2026-08-01。 */
    @NotNull(message = "分红月份不能为空")
    private LocalDate periodMonth;
    @Size(max = 500, message = "备注不能超过500个字符")
    private String remark;
    /** 可选订单收益归属ID；为空时封账该月份全部可用归属。 */
    private List<Long> allocationIds;
}
