package com.ruoyi.server.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 财务台账来源的可读摘要。
 *
 * <p>内部来源键仍通过 audit 保留，主展示字段只承载财务人员核对来源所需的摘要，
 * 避免把 sourceType/sourceId/sourceNo 等实现细节直接暴露在台账列表中。</p>
 */
@Data
public class FinanceLedgerSourceDetailVO {

    private Long ledgerId;
    private String sourceType;
    private String sourceTypeLabel;
    private String sourceNo;
    private String sourceSummary;
    private FinanceLedgerSourceContextVO sourceContext;
    /** 面向财务人员展示的业务编号，优先于内部 sourceNo。 */
    private String displayBusinessNo;
    /** 业务编号的中文含义，如购车订单号、推荐记录编号、保单号。 */
    private String displayBusinessNoLabel;
    private String businessType;
    private String businessTypeLabel;
    private Long storeId;
    private String storeName;
    private String beneficiaryName;
    private Long amountCents;
    private Long grossAmountCents;
    private Long taxAmountCents;
    private Long netAmountCents;
    private String settlementNo;
    private String settlementStatus;
    private String taxAdjustmentReason;
    private Long taxLedgerId;
    private String taxLedgerNo;
    private LocalDateTime settledTime;
    private LocalDateTime paidTime;
    private String ledgerStatus;
    private LocalDateTime occurredTime;
    private boolean sourceExists;
    private String sourceStatus;
    private String sourceStatusLabel;
    /** 来源记录存在时对应的前端动态路由名称；不存在时为空，前端不显示跳转入口。 */
    private String sourceRouteName;
    /** 路由查询参数仅包含业务记录定位所需的稳定主键/类型，不暴露内部审计字段。 */
    private Map<String, Object> sourceRouteQuery;
    private Map<String, Object> audit;
}
