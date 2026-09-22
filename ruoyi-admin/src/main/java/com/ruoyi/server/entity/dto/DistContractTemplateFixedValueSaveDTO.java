package com.ruoyi.server.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 合同模板类型固定值维护请求。 */
@Data
public class DistContractTemplateFixedValueSaveDTO {

    private Long id;

    @NotBlank(message = "合同模板类型不能为空")
    private String templateKey;

    @NotBlank(message = "固定值不能为空")
    @Size(max = 512, message = "固定值长度不能超过 512 个字符")
    private String fixedValue;

    @NotBlank(message = "固定值中文说明不能为空")
    @Size(max = 128, message = "固定值中文说明长度不能超过 128 个字符")
    private String description;

    private String remark;
}
