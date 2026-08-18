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
    private String insurerName;
    private String insuranceProductName;
    private Long approvedAmountCents;
    private Double annualRate;
    private Integer totalPeriods;
    private Long monthlyPaymentCents;
    private LocalDate firstRepaymentDate;
    private LocalDate expectedFundingDate;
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
