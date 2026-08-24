package com.ruoyi.backend.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 当前订单是否满足开具并归档购车发票的业务门禁。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PurchaseInvoiceEligibilityVO {
    private boolean eligible;
    private String reason;
    /** FULL 或 LOAN。 */
    private String flowType;
}
