package com.ruoyi.backend.entity.dto;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.time.LocalDate;
@Data public class InsuranceClaimSaveDTO { @NotNull private Long policyId; @NotBlank @Size(max=100) private String claimNo; @NotNull private LocalDate accidentDate; @Pattern(regexp="reported|assessing|settled|closed") private String status; @Min(0) private Long claimAmountCents; @NotBlank @Size(max=1000) private String description; }
