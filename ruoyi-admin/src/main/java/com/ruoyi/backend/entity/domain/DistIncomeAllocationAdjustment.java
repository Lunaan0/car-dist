package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 收益归属金额调整的不可变审计记录。
 *
 * <p>归属主表保存当前可结算金额以支持日常查询，本表逐次固化调整前后金额、原因和操作人，
 * 不允许通过更新主表覆盖既有财务调整事实。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_income_allocation_adjustment")
public class DistIncomeAllocationAdjustment extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long allocationId;
    private Long previousAmountCents;
    private Long adjustedAmountCents;
    private String adjustmentReason;
    private String adjustedBy;
    private LocalDateTime adjustedTime;
}
