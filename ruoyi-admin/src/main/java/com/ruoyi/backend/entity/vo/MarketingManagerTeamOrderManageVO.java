package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 后台营销主管团队订单的最小必要摘要。 */
@Data
public class MarketingManagerTeamOrderManageVO {
    private Long orderId;
    private String orderNo;
    private String ownerName;
    private String paymentType;
    private String orderStatus;
    private String purchaseStage;
    private Long totalAmountCents;
    private Long depositAmountCents;
    private LocalDateTime depositPaidTime;
    private LocalDateTime deliveredTime;
    private LocalDateTime createTime;
}
