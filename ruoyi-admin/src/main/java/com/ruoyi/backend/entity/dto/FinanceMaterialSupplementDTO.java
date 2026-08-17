package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 金融资料补件请求。
 * 仅允许通过 replaceMaterialId 精确替换当前已驳回附件；新版本继承原类型和自定义名称。
 */
@Data
public class FinanceMaterialSupplementDTO {
    @NotNull(message = "金融档案不能为空")
    private Long financeCaseId;

    @NotNull(message = "被替换资料不能为空")
    private Long replaceMaterialId;

    @Size(max = 32, message = "资料类型不能超过32个字符")
    private String materialType;

    @NotBlank(message = "文件名不能为空")
    @Size(max = 128, message = "文件名不能超过128个字符")
    private String fileName;

    @NotBlank(message = "OSS对象键不能为空")
    @Size(max = 512, message = "OSS对象键不能超过512个字符")
    private String objectKey;
}
