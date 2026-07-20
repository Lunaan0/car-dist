package com.ruoyi.backend.entity.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

/** 保单录入参数。生效保单必须具备完整的起止日期。 */
@Data
public class InsurancePolicySaveDTO {

    private Long id;

    @NotNull
    private Long orderId;

    private Long productId;

    @NotBlank
    @Size(max = 100)
    private String policyNo;

    @NotBlank
    @Size(max = 100)
    private String insurerName;

    @NotBlank
    @Size(max = 100)
    private String productName;

    @NotBlank
    @Size(max = 32)
    private String insuranceType;

    @Pattern(regexp = "draft|effective|expired|cancelled")
    private String status;

    private LocalDate effectiveDate;

    private LocalDate expiryDate;

    /**
     * 手工录入历史保单时传入实收保费；传入 newCarCalculation 时由服务端计算结果覆盖该字段。
     */
    @Min(0)
    private Long premiumCents;

    @NotNull
    @Min(0)
    private Long commissionCents;

    @Valid
    private NewCarInsuranceCalculationDTO newCarCalculation;

    @Size(max = 500)
    private String remark;
}
