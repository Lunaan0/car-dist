package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 财务现金台账。
 *
 * <p>一条记录对应一个已明确归属人的现金收益来源。股权、期权等非现金权益不写入本表，
 * 仍由 {@code dist_equity_grant} 单独管理，避免报表将权益额度误当作可提现金额。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_finance_ledger")
public class DistFinanceLedger extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String ledgerNo;
    private String ledgerType;
    private String businessType;
    private String sourceType;
    private Long sourceId;
    private String sourceNo;
    private Long beneficiaryUserId;
    private String beneficiaryName;
    private Long storeId;
    private Long amountCents;
    private String ledgerStatus;
    /** 结算单一对多关联；一笔台账只能进入一张结算单。 */
    private Long settlementId;
    /** 提现申请一对多关联；一笔台账只能进入一笔提现申请。 */
    private Long withdrawalId;
    private LocalDateTime occurredTime;
    private LocalDateTime availableTime;
    private String snapshotJson;
}
