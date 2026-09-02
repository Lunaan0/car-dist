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
    private String insurerName;

    @NotBlank
    @Size(max = 100)
    private String productName;

    @NotBlank
    @Size(max = 32)
    private String insuranceType;

    @Pattern(regexp = "draft|effective|expired|cancelled")
    private String status;

    @NotNull(message = "生效日期不能为空")
    private LocalDate effectiveDate;

    @NotNull(message = "到期日期不能为空")
    private LocalDate expiryDate;

    /**
     * 仅供没有订单保险报价的历史数据补录；正常购车订单由服务端使用下单报价覆盖该字段。
     * 传入 newCarCalculation 时，也只在订单没有报价快照时由服务端计算。
     */
    @Min(0)
    private Long premiumCents;

    @Min(value = 0, message = "保险实际返佣不能小于0")
    private Long rebateCents;

    @Valid
    private NewCarInsuranceCalculationDTO newCarCalculation;

    @Size(max = 500)
    private String remark;
}
