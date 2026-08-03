package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 后台更新学习分类展示配置的参数。 */
@Data
public class LearningCategorySaveDTO {

    @NotNull(message = "分类ID不能为空")
    private Long id;

    @NotBlank(message = "分类名称不能为空")
    @Size(max = 32, message = "分类名称不能超过32个字符")
    private String categoryName;

    @NotBlank(message = "分类简介不能为空")
    @Size(max = 255, message = "分类简介不能超过255个字符")
    private String summary;

    @Size(max = 255, message = "底部提示不能超过255个字符")
    private String footerTip;

    @Size(max = 500, message = "封面对象键不能超过500个字符")
    private String coverObjectKey;

    @NotNull(message = "排序不能为空")
    @Min(value = 0, message = "排序不能小于0")
    @Max(value = 9999, message = "排序不能大于9999")
    private Integer sortOrder;

    @NotBlank(message = "状态不能为空")
    private String status;
}

