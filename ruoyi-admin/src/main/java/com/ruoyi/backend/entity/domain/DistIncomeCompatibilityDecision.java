package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 同一订单、同一受益人的多收益兼容矩阵判定快照。 */
@Data
@TableName("dist_income_compatibility_decision")
public class DistIncomeCompatibilityDecision {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long sourceOrderId;
    private Long beneficiaryUserId;
    private String candidateIncomeType;
    private String decision;
    private String conflictIncomeType;
    private String reasonCode;
    private String ruleVersion;
    private String snapshotJson;
    private LocalDateTime createTime;
}
