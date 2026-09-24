package com.ruoyi.server.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 首次发起电子签当天分别调整指定年、月、日。 */
@Data
public class DistContractTemplateDateRuleSaveDTO {
    private Long id;
    @NotBlank(message = "合同模板类型不能为空")
    private String templateKey;
    @NotBlank(message = "日期规则说明不能为空")
    @Size(max = 128, message = "日期规则说明不能超过128个字符")
    private String description;
    @NotNull(message = "年份偏移不能为空")
    private Integer yearOffset;
    @NotNull(message = "月份偏移不能为空")
    private Integer monthOffset;
    @NotNull(message = "天数偏移不能为空")
    private Integer dayOffset;
    private String remark;
}
