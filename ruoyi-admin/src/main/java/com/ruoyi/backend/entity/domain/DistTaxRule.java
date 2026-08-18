package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 按受益角色和收益类型生效的单一税率及自然月免征额。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_tax_rule")
public class DistTaxRule extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String roleLevel;
    private String incomeType;
    private BigDecimal taxRate;
    private Long exemptionCents;
    private LocalDateTime effectiveFrom;
    private LocalDateTime effectiveTo;
    private String ruleVersion;
    private Boolean enabled;
}
