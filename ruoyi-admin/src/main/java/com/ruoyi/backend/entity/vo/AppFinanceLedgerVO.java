package com.ruoyi.backend.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * App 端可见的财务台账记录。
 *
 * <p>仅包含门店经营查询需要的业务事实字段。结算单、提现申请、受益人和来源记录的内部 ID，
 * 以及可能承载审计信息的快照 JSON 均不向 App 客户端下发。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AppFinanceLedgerVO {

    private Long id;
    /** 记录来源：ledger-已生成财务台账，allocation-尚未入账的订单收益归属。 */
    private String recordSource;
    /** 是否为尚未入账、仅供展示的预估收益。 */
    private Boolean estimated;
    /** 按财务状态转换后的 App 展示状态，状态码仍由 ledgerStatus 原样保留。 */
    private String displayStatus;
    private String ledgerNo;
    private String ledgerType;
    private String businessType;
    private String sourceType;
    private String sourceNo;
    private String beneficiaryName;
    private Long amountCents;
    private String ledgerStatus;
    private LocalDateTime occurredTime;
    private LocalDateTime availableTime;

}
