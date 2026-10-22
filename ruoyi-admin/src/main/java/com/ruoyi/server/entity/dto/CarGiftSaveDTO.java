package com.ruoyi.server.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 礼品库保存参数。 */
@Data
public class CarGiftSaveDTO {
    private Long id;

    @NotBlank(message = "礼品名称不能为空")
    @Size(max = 100, message = "礼品名称不能超过100个字符")
    private String giftName;

    @Size(max = 64, message = "礼品分类不能超过64个字符")
    private String categoryName;

    @Size(max = 512, message = "礼品图片对象键不能超过512个字符")
    private String imageObjectKey;

    /** 旧版调用方仍传图片 URL 时的兼容入参；新调用方应只提交 imageObjectKey。 */
    @Size(max = 1000, message = "礼品图片地址不能超过1000个字符")
    private String imageUrl;

    @Size(max = 255, message = "规格说明不能超过255个字符")
    private String specification;

    @NotBlank(message = "计量单位不能为空")
    @Size(max = 20, message = "计量单位不能超过20个字符")
    private String unit;

    @Min(value = 0, message = "参考价不能小于0")
    private Long referencePriceCents;

    @Pattern(regexp = "enabled|disabled", message = "礼品状态不合法")
    private String status;

    @Min(value = 0, message = "排序不能小于0")
    @Max(value = 32767, message = "排序不能超过32767")
    private Integer sortOrder;

    @Size(max = 500, message = "备注不能超过500个字符")
    private String remark;
}
