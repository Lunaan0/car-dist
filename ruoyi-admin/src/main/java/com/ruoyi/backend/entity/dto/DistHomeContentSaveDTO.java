package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 车主首页内容位新增、编辑参数。 */
@Data
public class DistHomeContentSaveDTO {

    private Long id;

    @NotBlank(message = "标题不能为空")
    @Size(max = 64, message = "标题长度不能超过64个字符")
    private String title;

    @NotBlank(message = "内容类型不能为空")
    private String contentType;

    @NotBlank(message = "请上传封面")
    @Size(max = 500, message = "封面对象键长度不能超过500个字符")
    private String coverObjectKey;

    @Size(max = 500, message = "目标地址长度不能超过500个字符")
    private String targetUrl;

    @Size(max = 500, message = "内容对象键长度不能超过500个字符")
    private String contentObjectKey;

    @NotNull(message = "排序不能为空")
    @Min(value = 0, message = "排序不能小于0")
    @Max(value = 9999, message = "排序不能大于9999")
    private Integer sortOrder;

    @NotBlank(message = "状态不能为空")
    private String status;
}
