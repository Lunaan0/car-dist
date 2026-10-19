package com.ruoyi.server.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 金融部贷款结清工作台的可读字段；内部主键只供操作请求使用。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DistLoanSettlementWorkVO {
    /** 内部工单主键，前端审核、报价和付款操作时回传，不在表格中展示。 */
    private Long id;
    /** 内部贷款订单主键，上传付款凭证时使用，不在表格中展示。 */
    private Long loanOrderId;

    private String beneficiaryName;
    private String beneficiaryPhone;
    private String loanOrderNo;
    private String loanModelName;
    private String loanVariantName;
    private String financeInstitutionName;
    private Integer validReferralCount;
    private Integer targetReferralCount;
    private Long bankQuoteCents;
    private Long actualPayoffCents;
    private LocalDate quoteExpiryDate;
    private String settlementStatus;
    /** 历史工单可能没有提交时间，前端可使用创建时间作为展示回退值。 */
    private LocalDateTime submittedTime;
    private LocalDateTime createTime;
}
