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
    /** 灵活选单批次使用 flexible；历史自然月批次保持 monthly。 */
    private String batchMode;
    /** 灵活批次创建请求的永久幂等键。 */
    private String requestId;
    /** 创建时冻结的收益明细 JSON，用于审计和一致性校验。 */
    private String selectionJson;
    private Long referenceAmountCents;
    /** 批次金额调整和入账使用的乐观锁版本。 */
    private Long version;
}
