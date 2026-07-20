package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 财务提现申请及审核、付款登记。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_finance_withdrawal")
public class DistFinanceWithdrawal extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String withdrawalNo;
    private Long applicantUserId;
    private String applicantName;
    private Long applyAmountCents;
    private String auditStatus;
    private String auditBy;
    private LocalDateTime auditTime;
    private String auditRemark;
    private String paidBy;
    private LocalDateTime paidTime;
}
