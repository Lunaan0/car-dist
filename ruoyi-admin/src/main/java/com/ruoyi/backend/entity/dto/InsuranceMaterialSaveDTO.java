package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 保单资料归档参数，仅保存受控对象存储键，不接受外部 URL。 */
@Data
public class InsuranceMaterialSaveDTO {
    @NotNull
    private Long policyId;
    @NotBlank
    @Size(max = 32)
    private String materialType;
    @NotBlank
    @Size(max = 128)
    private String fileName;
    @NotBlank
    @Size(max = 512)
    private String objectKey;
}
