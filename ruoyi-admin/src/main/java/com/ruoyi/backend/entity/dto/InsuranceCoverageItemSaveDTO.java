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

    /**
     * 保障项目编码由服务端在新增时自动生成，前端传入的值不会参与保存。
     * 保留该字段只用于编辑回显及兼容历史调用方。
     */
    @Size(max = 32)
    private String itemCode;

    @NotBlank(message = "保障项目名称不能为空")
    @Size(max = 100)
    private String itemName;

    @NotBlank(message = "保险分类不能为空")
    @Size(max = 32)
    @Pattern(regexp = "交强险|商业保险|附加险", message = "保险分类不合法")
    private String insuranceType;

    /**
     * 历史兼容字段。分类由服务端根据 insuranceType 单向推导，调用方无需传入，
     * 即使传入也不会被直接保存，避免对外暴露两个容易相互矛盾的分类字段。
     */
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
