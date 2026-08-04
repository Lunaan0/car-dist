package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 营销主管在 App 端管理团队订单时可见的最小必要订单摘要，不下发证件、贷款资料等敏感信息。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "营销主管团队购车订单摘要")
public class AppManagerTeamOrderVO {
    private Long orderId;
    private String orderNo;
    private String ownerName;
    private String paymentType;
    private String orderStatus;
    private String purchaseStage;
    private Long totalAmountCents;
    private Long depositAmountCents;
    private LocalDateTime depositPaidTime;
    private LocalDateTime contractSignedTime;
    private LocalDateTime finalPaymentPaidTime;
    private LocalDateTime deliveredTime;
    private LocalDateTime createTime;
}
