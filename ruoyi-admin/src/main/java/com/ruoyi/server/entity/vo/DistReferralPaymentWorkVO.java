package com.ruoyi.server.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 金融部月供代还工作台所需的业务信息；主键仅用于操作，不作为展示字段。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DistReferralPaymentWorkVO {
    /** 内部工单主键，前端审核和付款操作时回传，不在表格中展示。 */
    private Long id;
    /** 内部贷款订单主键，上传付款凭证时使用，不在表格中展示。 */
    private Long loanOrderId;

    private String beneficiaryName;
    private String beneficiaryPhone;
    private String loanOrderNo;
    private String loanModelName;
    private String loanVariantName;
    private String financeInstitutionName;
    private String referralCustomerName;
    private String referralVehicleName;
    private String referralOrderNo;
    private Integer repaymentPeriodNo;
    private LocalDate repaymentDueDate;
    private Long amountCents;
    private String benefitStatus;
    /** 历史工单可能没有提交时间，前端可使用创建时间作为展示回退值。 */
    private LocalDateTime submittedTime;
    private LocalDateTime createTime;
}
