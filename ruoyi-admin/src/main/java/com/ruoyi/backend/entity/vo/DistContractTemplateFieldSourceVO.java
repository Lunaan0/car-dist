package com.ruoyi.backend.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 后台配置企宗模板文本控件时可选择的合同业务字段。 */
@Data
@AllArgsConstructor
public class DistContractTemplateFieldSourceVO {

    /** 合同 content_snapshot 中的字段名。 */
    private String key;
    private String label;
    /** 推荐的字段转换方式，仅用于后台初始化，保存时仍以映射配置为准。 */
    private String transformType;
    /** 最近一份同类合同或当前主体能够提供的示例值。 */
    private String previewValue;
    /** true 表示 previewValue 是实际可展示的值；false 表示只能在生成合同时解析。 */
    private boolean previewAvailable;
}
