package com.ruoyi.server.entity.vo;

import lombok.Data;

import java.time.LocalDate;

/** 财务台账来源关联的原始业务字段，由页面按来源类型转换为展示文案。 */
@Data
public class FinanceLedgerSourceContextVO {

    /** 来源子类型，例如推荐奖励类型或收益归属的业务来源类型。 */
    private String sourceSubtype;
    private String businessNo;
    private Long orderId;
    private String orderNo;
    private Long storeId;
    private String storeName;
    private Long policyId;
    private String policyNo;
    private Long settlementId;
    private String settlementNo;
    private Long dividendBatchId;
    private String dividendBatchNo;
    private LocalDate periodMonth;
    private Long targetLedgerId;
    private String targetLedgerNo;
    private String reason;
    /** 来源主记录是否存在；未知来源类型时为空，不把“未识别”误报为记录缺失。 */
    private Boolean sourceRecordExists;
    /** 关联订单、门店等业务记录是否存在；存在历史快照时仍可展示快照值。 */
    private Boolean relatedRecordExists;
    private String relatedEntityType;
}
