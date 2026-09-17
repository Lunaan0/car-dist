package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 模板发起方控件与合同业务快照字段映射。 */
@Data
public class DistContractTemplateFieldMappingSaveDTO {
    private Long id;
    private String componentName;
    private String sourceKey;
    private String valueType;
    private String transformType;
    private Boolean required;
    private String defaultValue;
    private String enabled;
}
