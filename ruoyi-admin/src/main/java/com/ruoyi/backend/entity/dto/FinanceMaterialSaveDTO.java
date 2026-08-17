package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 已上传资料的元数据。objectKey 必须是 OSS 返回的对象键，不能传入可访问 URL。 */
@Data
public class FinanceMaterialSaveDTO {
    @NotBlank(message = "资料类型不能为空")
    @Size(max = 32, message = "资料类型不能超过32个字符")
    private String materialType;
    @Size(max = 64, message = "资料名称不能超过64个字符")
    private String materialName;
    @NotBlank(message = "文件名不能为空")
    @Size(max = 128, message = "文件名不能超过128个字符")
    private String fileName;
    @NotBlank(message = "OSS对象键不能为空")
    @Size(max = 512, message = "OSS对象键不能超过512个字符")
    private String objectKey;
}
