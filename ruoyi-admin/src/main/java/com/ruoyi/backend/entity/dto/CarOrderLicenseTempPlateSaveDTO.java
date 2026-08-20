package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 登记临牌办理方式及已上传凭证。 */
@Data
public class CarOrderLicenseTempPlateSaveDTO {
    @NotNull(message = "上牌工单ID不能为空")
    private Long licenseId;
    @NotBlank(message = "临牌办理方式不能为空")
    private String tempPlateMode;
    @NotBlank(message = "临牌凭证不能为空")
    private String objectKey;
    @NotBlank(message = "临牌文件名不能为空")
    private String fileName;
}
