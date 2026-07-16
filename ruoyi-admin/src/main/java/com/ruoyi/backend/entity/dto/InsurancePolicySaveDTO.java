package com.ruoyi.backend.entity.dto;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.time.LocalDate;
/** 保单录入参数。生效保单必须具备完整的起止日期。 */
@Data public class InsurancePolicySaveDTO {
    private Long id;
    @NotNull private Long orderId;
    private Long productId;
    @NotBlank @Size(max=100) private String policyNo;
    @NotBlank @Size(max=100) private String insurerName;
    @NotBlank @Size(max=100) private String productName;
    @NotBlank @Size(max=32) private String insuranceType;
    @Pattern(regexp="draft|effective|expired|cancelled") private String status;
    private LocalDate effectiveDate; private LocalDate expiryDate;
    @NotNull @Min(0) private Long premiumCents;
    @NotNull @Min(0) private Long commissionCents;
    @Size(max=500) private String remark;
}
