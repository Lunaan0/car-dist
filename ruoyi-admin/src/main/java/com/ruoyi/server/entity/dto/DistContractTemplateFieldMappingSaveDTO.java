package com.ruoyi.server.entity.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import lombok.Data;

/** 模板发起方控件与合同业务快照字段映射。 */
@Data
public class DistContractTemplateFieldMappingSaveDTO {
    private Long id;
    /** 兼容升级期间尚未刷新的后台页面提交旧字段名。 */
    @JsonAlias("componentName")
    private String componentId;
    /** 固定值模式必须引用当前模板类型下的固定值配置。 */
    private Long fixedValueId;
    private String sourceKey;
    private String valueType;
    private String transformType;
    private Boolean required;
    private String defaultValue;
    private String enabled;
}
