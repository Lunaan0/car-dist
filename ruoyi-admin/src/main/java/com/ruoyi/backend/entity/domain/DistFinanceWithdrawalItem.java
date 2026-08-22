package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 一笔提现按金额占用多条台账，最后一条允许部分占用。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_finance_withdrawal_item")
public class DistFinanceWithdrawalItem extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long withdrawalId;
    private Long ledgerId;
    private Long allocatedAmountCents;
    private String allocationStatus;
}
