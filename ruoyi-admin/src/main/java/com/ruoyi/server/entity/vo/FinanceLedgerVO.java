package com.ruoyi.server.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 财务台账管理视图，不下发计算快照和后台更新审计字段。 */
@Data
public class FinanceLedgerVO {

    private Long id;
    private String ledgerNo;
    private String ledgerType;
    private String businessType;
    private String sourceType;
    private Long sourceId;
    private String sourceNo;
    /** 面向财务人员的来源类型标签，避免在列表中暴露内部编码。 */
    private String sourceTypeLabel;
    /** 列表摘要；详情接口会补充完整业务信息。 */
    private String sourceSummary;
    private FinanceLedgerSourceContextVO sourceContext;
    private Long beneficiaryUserId;
    private String beneficiaryName;
    private Long storeId;
    private Long amountCents;
    private Long grossAmountCents;
    private Long taxAmountCents;
    private Long netAmountCents;
    private Long effectiveAmountCents;
    private String settlementNo;
    private String settlementStatus;
    private String taxAdjustmentReason;
    private Long taxLedgerId;
    private String taxLedgerNo;
    private LocalDateTime settledTime;
    private LocalDateTime paidTime;
    private String ledgerStatus;
    private Long settlementId;
    private Long withdrawalId;
    private LocalDateTime occurredTime;
    private LocalDateTime availableTime;
    private String reversalReason;
    private String reversedBy;
    private LocalDateTime reversedTime;

    /** 汽车直推下单/交付奖励的稳定结算组键，格式为订单ID:受益用户ID。 */
    private String referralSettlementGroupKey;
    /** 同一推荐奖励组的另一笔台账 ID，用于后台选择联动。 */
    private Long pairedLedgerId;
    /** 配对台账金额，跨分页联动时用于展示实际合计金额。 */
    private Long pairedLedgerAmountCents;
    /** 推荐奖励组是否已具备两笔可结算台账。 */
    private Boolean referralSettlementGroupComplete;
    /** 推荐奖励组不完整时的阻塞原因。 */
    private String referralSettlementGroupBlockReason;
    /** car_order_bonus / car_delivery_bonus。 */
    private String referralRewardType;
}
