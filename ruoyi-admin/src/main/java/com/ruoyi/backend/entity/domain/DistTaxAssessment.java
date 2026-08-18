package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/** 结算入账时固化的月度累计核税结果。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_tax_assessment")
public class DistTaxAssessment extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long beneficiaryUserId;
    private LocalDate taxMonth;
    private String roleLevel;
    private String incomeType;
    private String sourceType;
    private Long sourceId;
    private Long grossAmountCents;
    private Long cumulativeGrossCents;
    private Long computedTaxCents;
    private Long taxAdjustmentCents;
    private Long finalTaxCents;
    private Long netAmountCents;
    private String ruleVersion;
    private String ruleSnapshotJson;
    private String adjustmentReason;
}
