package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** 金融后台档案及订单快照展示对象。 */
@Data
public class FinanceCaseVO {
    private Long id;
    private Long orderId;
    private String orderNo;
    private String customerName;
    private String variantName;
    private String paymentType;
    private String status;
    private String institutionName;
    private String productName;
    private Long applicationAmountCents;
    /** 订单申请贷款年限原值，用于后台在审批方案为空时提供录入默认值。 */
    private Integer orderLoanYears;
    /** 订单申请月供原值，用于后台录入建议；不代表银行最终审批月供。 */
    private Long orderMonthlyPaymentCents;
    /** 订单记录的下一还款日原值；为空时必须以银行还款计划为准。 */
    private LocalDate orderNextPaymentDate;
    private String insurerName;
    private String insuranceProductName;
    private Long approvedAmountCents;
    private Double annualRate;
    private Integer totalPeriods;
    private Long monthlyPaymentCents;
    private LocalDate firstRepaymentDate;
    private LocalDate expectedFundingDate;
    private LocalDateTime finalPaymentPaidTime;
    private Boolean canStartFunding;
    private String fundingBlockingReason;
    private LocalDateTime fundedTime;
    private Long fundedAmountCents;
    private String reductionReason;
    private LocalDate actualFundingDate;
    private Long actualMonthlyPaymentCents;
    private Integer actualTotalPeriods;
    private LocalDate actualFirstRepaymentDate;
    private com.ruoyi.backend.entity.domain.CarFinanceApplication application;
    private String rejectionReason;
    private String remark;
    private LocalDateTime createTime;
    private List<FinanceMaterialVO> materials;
    private List<FinanceApprovalRecordVO> approvalRecords;
    private List<FinanceRepaymentRecordVO> repaymentRecords;
}
