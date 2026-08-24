package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 已通过牌证私有上传接口上传的资料元数据。 */
@Data
public class CarOrderLicenseMaterialSaveDTO {
    @NotBlank(message = "资料类型不能为空")
    @Size(max = 32, message = "资料类型不能超过32个字符")
    private String materialType;
    @NotBlank(message = "文件名不能为空")
    @Size(max = 128, message = "文件名不能超过128个字符")
    private String fileName;
    @NotBlank(message = "OSS对象键不能为空")
    @Size(max = 512, message = "OSS对象键不能超过512个字符")
    private String objectKey;
    @Size(max = 128, message = "文件类型不能超过128个字符")
    private String contentType;
    private Long fileSize;
}
