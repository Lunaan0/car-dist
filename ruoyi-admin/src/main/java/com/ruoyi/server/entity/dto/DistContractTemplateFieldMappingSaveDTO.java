package com.ruoyi.server.entity.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import lombok.Data;
import java.util.ArrayList;
import java.util.List;

/** 模板发起方控件与合同业务快照字段映射。 */
@Data
public class DistContractTemplateFieldMappingSaveDTO {
    private Long id;
    /** 兼容升级期间尚未刷新的后台页面提交旧字段名。 */
    @JsonAlias("componentName")
    private String componentId;
    /** 固定值模式必须引用当前模板类型下的固定值配置。 */
    private Long fixedValueId;
    private Long dateRuleId;
    /** 单选选项模式配置：sourceValue 必须唯一，optionName 必须非空。 */
    private List<OptionMapping> optionMappings = new ArrayList<>();
    /** YEAR、MONTH、DAY 或 FULL_DATE。 */
    private String datePart;
    private String sourceKey;
    private String valueType;
    private String transformType;
    private Boolean required;
    private String defaultValue;
    private String enabled;

    @Data
    public static class OptionMapping {
        private String sourceValue;
        private String optionName;
    }
}
