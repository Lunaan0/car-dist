package com.ruoyi.server.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 首次发起电子签当天加指定天数或自然月数。 */
@Data
public class DistContractTemplateDateRuleSaveDTO {
    private Long id;
    @NotBlank(message = "合同模板类型不能为空")
    private String templateKey;
    @NotBlank(message = "日期规则说明不能为空")
    @Size(max = 128, message = "日期规则说明不能超过128个字符")
    private String description;
    @NotBlank(message = "日期偏移单位不能为空")
    private String offsetUnit;
    @NotNull(message = "日期偏移数量不能为空")
    private Integer offsetValue;
    private String remark;
}
