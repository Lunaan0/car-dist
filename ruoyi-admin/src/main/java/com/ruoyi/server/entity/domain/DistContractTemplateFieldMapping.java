package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 企宗电子签模板发起方控件与业务快照字段的映射。
 *
 * <p>流程、控件和参与方规则由企宗电子签后台维护；本表只保存本系统在
 * CreateDocument 时需要填充的业务字段映射。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_contract_template_field_mapping")
public class DistContractTemplateFieldMapping extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long templateId;
    /** 企宗模板发起方填写控件的稳定 ComponentId，例如 ComponentId_1。 */
    private String componentId;
    /** 固定值模式使用的模板类型固定值主键；业务字段模式为空。 */
    private Long fixedValueId;
    /** 相对日期模式引用的规则及其冻结参数；与业务字段、固定值互斥。 */
    private Long dateRuleId;
    private String datePart;
    /** 规则引用的冻结参数，避免规则修改后影响已保存模板校验和合同快照。 */
    private Integer dateYearOffset;
    private Integer dateMonthOffset;
    private Integer dateDayOffset;
    /** 单选选项模式的业务值到企宗选项名称映射，JSON 数组保存。 */
    private String optionMappings;
    private String sourceKey;
    private String valueType;
    private String transformType;
    private Boolean required;
    private String defaultValue;
    private String enabled;
}
