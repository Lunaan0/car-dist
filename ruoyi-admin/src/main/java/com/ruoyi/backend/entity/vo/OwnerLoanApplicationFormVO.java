package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.entity.domain.CarFinanceApplication;
import lombok.Builder;
import lombok.Data;

/** 车主贷款申请页面使用的订单摘要和申请表。 */
@Data @Builder
public class OwnerLoanApplicationFormVO {
    private Long orderId;
    private String orderNo;
    private String variantName;
    private Long carPriceCents;
    private Long applicationAmountCents;
    private Boolean editable;
    private CarFinanceApplication application;
}
