package com.ruoyi.backend.entity.dto;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.time.LocalDate;
@Data public class InsuranceFollowupSaveDTO { @NotNull private Long policyId; private LocalDate followupDate; @Pattern(regexp="pending|contacted|quoted|renewed|lost") private String followupStatus; @NotBlank @Size(max=1000) private String followupContent; private LocalDate nextFollowupDate; }
