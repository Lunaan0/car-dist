package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 按合同模板类型维护的相对日期规则；实际日期在首次发起电子签时冻结。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_contract_template_date_rule")
public class DistContractTemplateDateRule extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String templateKey;
    private String description;
    /** 以 Asia/Shanghai 的首次发起日为基准，分别调整年、月、日。 */
    private Integer yearOffset;
    private Integer monthOffset;
    private Integer dayOffset;
}
