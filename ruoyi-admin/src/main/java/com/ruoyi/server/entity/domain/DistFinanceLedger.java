package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.annotation.Excel;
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
    @Excel(name = "台账ID")
    private Long id;

    @Excel(name = "台账编号", width = 24)
    private String ledgerNo;

    /**
     * 业务事件维度唯一键，其中包含分佣层级，保证同一用户兼任多级时不会被错误合并。
     */
    private String idempotencyKey;

    @Excel(name = "台账类型", width = 20)
    private String ledgerType;
    @Excel(name = "业务类型", width = 20)
    private String businessType;
    @Excel(name = "来源类型", width = 20)
    private String sourceType;
    @Excel(name = "来源记录ID")
    private Long sourceId;
    @Excel(name = "来源单据号", width = 24)
    private String sourceNo;
    @Excel(name = "受益用户ID")
    private Long beneficiaryUserId;
    @Excel(name = "受益人姓名", width = 16)
    private String beneficiaryName;
    @Excel(name = "门店ID")
    private Long storeId;
    @Excel(name = "金额（分）", width = 16)
    private Long amountCents;
    @Excel(name = "台账状态", width = 16)
    private String ledgerStatus;
    /** 结算单一对多关联；一笔台账只能进入一张结算单。 */
    @Excel(name = "结算单ID")
    private Long settlementId;
    /** 提现申请一对多关联；一笔台账只能进入一笔提现申请。 */
    @Excel(name = "提现申请ID")
    private Long withdrawalId;
    /** 现金台账对应的利润项，便于财务审计利润、分佣与提现链路。 */
    private Long profitItemId;
    @Excel(name = "发生时间", width = 20, dateFormat = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime occurredTime;
    @Excel(name = "可用时间", width = 20, dateFormat = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime availableTime;
    private String snapshotJson;
    /** test/production/mixed 来源证据；未知或混合来源禁止在线出款。 */
    private String moneyEnvironment;
    /** 冲正后仍保留原台账、原结算与原提现关联，便于审计追溯。 */
    private String reversalReason;
    private String reversedBy;
    private LocalDateTime reversedTime;
}
