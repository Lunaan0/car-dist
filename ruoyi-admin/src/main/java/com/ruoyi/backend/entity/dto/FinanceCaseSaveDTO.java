package com.ruoyi.backend.entity.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/** 金融专员录入的贷款方案和资料。金额字段统一使用分。 */
@Data
public class FinanceCaseSaveDTO {
    @NotNull(message = "订单不能为空")
    private Long orderId;
    @NotBlank(message = "贷款机构不能为空")
    @Size(max = 100, message = "贷款机构不能超过100个字符")
    private String institutionName;
    @NotBlank(message = "金融产品不能为空")
    @Size(max = 100, message = "金融产品不能超过100个字符")
    private String productName;
    @NotNull(message = "审批金额不能为空")
    @Min(value = 1, message = "审批金额必须大于0")
    private Long approvedAmountCents;
    @Size(max = 500, message = "降额原因不能超过500个字符")
    private String reductionReason;
    @NotNull(message = "年利率不能为空")
    @DecimalMin(value = "0.0", message = "年利率不能小于0")
    @DecimalMax(value = "100.0", message = "年利率不能大于100")
    private Double annualRate;
    @NotNull(message = "贷款期数不能为空")
    @Min(value = 1, message = "贷款期数至少为1")
    @Max(value = 120, message = "贷款期数不能超过120")
    private Integer totalPeriods;
    @NotNull(message = "月供不能为空")
    @Min(value = 1, message = "月供必须大于0")
    private Long monthlyPaymentCents;
    @NotNull(message = "首期还款日不能为空")
    private LocalDate firstRepaymentDate;
    @Size(max = 255, message = "备注不能超过255个字符")
    private String remark;
    @Valid
    private List<FinanceMaterialSaveDTO> materials;
}
