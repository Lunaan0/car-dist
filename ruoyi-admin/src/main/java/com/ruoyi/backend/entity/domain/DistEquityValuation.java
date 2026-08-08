package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 总部发布的股权期权参考估值，仅用于展示，不构成收益承诺。 */
@Data
@EqualsAndHashCode(callSuper = false)
@TableName("dist_equity_valuation")
public class DistEquityValuation extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private LocalDate valuationDate;
    private BigDecimal referenceUnitPrice;
    private String currency;
    private String valuationNote;
    private String enabled;
}
