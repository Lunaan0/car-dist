package com.ruoyi.backend.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * App 端可见的财务台账记录。
 *
 * <p>仅包含门店经营查询需要的业务事实字段。结算金额、来源投影和展示状态由服务端按当前店长权限
 * 计算；提现内部信息和可能承载审计信息的快照 JSON 不向 App 客户端下发。</p>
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
    /** 结算关联的税前金额，未进入结算时为空。 */
    private Long grossAmountCents;
    /** 当前台账按税前金额分摊的最终扣税金额，单位分。 */
    private Long taxAmountCents;
    /** 结算关联的审核后净额，单位分。 */
    private Long netAmountCents;
    /** 当前页面应使用的实际收益金额；结算确认后为税后净额，否则为原始金额。 */
    private Long effectiveAmountCents;
    private String settlementNo;
    private String settlementStatus;
    private String taxAdjustmentReason;
    private Long taxLedgerId;
    private String taxLedgerNo;
    private LocalDateTime settledTime;
    private LocalDateTime paidTime;
    /** 推荐门店奖励的来源投影；普通订单收益为空。 */
    private Long promotionStoreId;
    private String promotionStoreName;
    private Long promotionRecordId;
    private String promotionContractStatus;
    private LocalDateTime promotionSignedTime;
    private String ledgerStatus;
    private LocalDateTime occurredTime;
    private LocalDateTime availableTime;

}
