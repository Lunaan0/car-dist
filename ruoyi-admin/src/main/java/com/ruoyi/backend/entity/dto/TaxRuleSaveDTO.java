package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class TaxRuleSaveDTO {
    private Long id;
    @NotBlank(message = "适用角色不能为空")
    private String roleLevel;
    @NotBlank(message = "收益类型不能为空")
    private String incomeType;
    @NotNull(message = "税率不能为空")
    @DecimalMin(value = "0.0000", message = "税率不能小于0")
    @DecimalMax(value = "100.0000", message = "税率不能大于100")
    private BigDecimal taxRate;
    @NotNull(message = "免征额不能为空")
    @Min(value = 0, message = "免征额不能小于0")
    private Long exemptionCents;
    @NotNull(message = "生效时间不能为空")
    private LocalDateTime effectiveFrom;
    private LocalDateTime effectiveTo;
    @NotNull(message = "启用状态不能为空")
    private Boolean enabled;
    @Size(max = 500, message = "备注不能超过500个字符")
    private String remark;
}
