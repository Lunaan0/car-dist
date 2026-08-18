package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 区域代理自然月分红封账批次。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_dividend_batch")
public class DistDividendBatch extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String batchNo;
    private LocalDate periodMonth;
    private String batchStatus;
    private Integer allocationCount;
    private Integer beneficiaryCount;
    private Long grossAmountCents;
    private Long taxAmountCents;
    private Long netAmountCents;
    private String settledBy;
    private LocalDateTime settledTime;
}
