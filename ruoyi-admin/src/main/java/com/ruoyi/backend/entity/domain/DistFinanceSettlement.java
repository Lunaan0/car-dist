package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 财务结算单，冻结一组待结算现金台账后由财务核税确认并转入可提现台账。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_finance_settlement")
public class DistFinanceSettlement extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String settlementNo;
    private Long beneficiaryUserId;
    private String beneficiaryName;
    private String ledgerType;
    private Long totalAmountCents;
    /** 结算确认时固化的税前收益，历史 totalAmountCents 保留作为兼容字段。 */
    private Long grossAmountCents;
    private Long computedTaxCents;
    private Long taxAdjustmentCents;
    private Long finalTaxCents;
    private Long netAmountCents;
    /** 命中的税务规则完整快照，后续调整规则不会改写历史结算。 */
    private String taxRuleSnapshotJson;
    /** 逐笔核税保存的乐观锁版本。 */
    private Long taxReviewVersion;
    private Integer ledgerCount;
    private String settlementStatus;
    private LocalDate periodStart;
    private LocalDate periodEnd;
    private String confirmedBy;
    private LocalDateTime confirmedTime;
    private String paidBy;
    private LocalDateTime paidTime;
    /** 历史结算付款凭证字段；新的实际付款凭证记录在提现单上。 */
    private String paymentVoucherNo;
    private String paymentChannel;
}
