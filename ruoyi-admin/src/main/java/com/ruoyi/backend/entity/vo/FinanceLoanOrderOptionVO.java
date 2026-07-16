package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 尚未建立金融档案的贷款订单选项。 */
@Data
public class FinanceLoanOrderOptionVO {
    private Long orderId;
    private String orderNo;
    private String customerName;
    private String variantName;
    private Long loanAmountCents;
    private Long monthlyPaymentCents;
}
