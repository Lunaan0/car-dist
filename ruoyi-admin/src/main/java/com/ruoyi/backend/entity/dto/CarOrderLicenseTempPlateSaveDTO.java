package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** 登记临牌办理方式及已上传凭证。 */
@Data
public class CarOrderLicenseTempPlateSaveDTO {
    @NotNull(message = "上牌工单ID不能为空")
    private Long licenseId;
    /** 兼容旧后台请求；服务端只接受与车主已选方式相同的值。 */
    private String tempPlateMode;
    /** 临牌号码允许为空，便于仅凭证先行归档。 */
    private String tempPlateNo;
    @NotBlank(message = "临牌凭证不能为空")
    private String objectKey;
    @NotBlank(message = "临牌文件名不能为空")
    private String fileName;
}
