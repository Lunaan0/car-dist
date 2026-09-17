package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 腾讯电子签模板发起方控件与业务快照字段的映射。
 *
 * <p>流程、控件和参与方规则由腾讯电子签后台维护；本表只保存本系统在
 * CreateDocument 时需要填充的业务字段映射。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_contract_template_field_mapping")
public class DistContractTemplateFieldMapping extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long templateId;
    private String componentName;
    private String sourceKey;
    private String valueType;
    private String transformType;
    private Boolean required;
    private String defaultValue;
    private String enabled;
}
