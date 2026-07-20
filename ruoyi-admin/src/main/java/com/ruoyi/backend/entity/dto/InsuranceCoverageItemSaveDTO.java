package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 保险保障项目维护参数。 */
@Data
public class InsuranceCoverageItemSaveDTO {

    private Long id;

    @NotBlank(message = "保障项目编码不能为空")
    @Size(max = 32)
    private String itemCode;

    @NotBlank(message = "保障项目名称不能为空")
    @Size(max = 100)
    private String itemName;

    @NotBlank(message = "保险类型不能为空")
    @Size(max = 32)
    private String insuranceType;

    @NotBlank(message = "项目分类不能为空")
    @Pattern(regexp = "mandatory|commercial|additional", message = "项目分类不合法")
    private String itemCategory;

    @NotBlank(message = "保障说明不能为空")
    @Size(max = 1000)
    private String coverageDescription;

    private Integer sortOrder;

    @Min(value = 0, message = "默认保费不能小于0")
    private Long defaultPremiumCents;

    @Pattern(regexp = "enabled|disabled", message = "保障项目状态只能为enabled或disabled")
    private String status;

    @Size(max = 255)
    private String remark;
}
