package com.ruoyi.backend.entity.dto;

import lombok.Data;

/**
 * 消息场景可插入的模板变量。
 *
 * <p>key 是业务代码在运行时提供参数时使用的稳定英文键；label 仅用于配置页展示中文名称。
 * 该对象由后端场景目录实时装配，不参与消息配置持久化。</p>
 */
@Data
public class DistMessageNotifyTemplateVariableDTO {

    private String key;

    private String label;

    public DistMessageNotifyTemplateVariableDTO() {
    }

    public DistMessageNotifyTemplateVariableDTO(String key, String label) {
        this.key = key;
        this.label = label;
    }
}
