package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 按电子合同模板类型维护的固定字段值。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_contract_template_fixed_value")
public class DistContractTemplateFixedValue extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 对应 ContractType 的稳定编码。 */
    private String templateKey;

    /** 实际发送给企宗普通文本控件的值，保留业务需要的原文。 */
    private String fixedValue;

    /** 管理员阅读和字段映射下拉框使用的中文说明。 */
    private String description;
}
