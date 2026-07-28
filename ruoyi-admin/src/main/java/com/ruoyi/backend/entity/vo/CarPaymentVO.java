package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 返回给管理端的原始支付流水字段；金额保持“分”口径，由前端格式化展示。 */
@Data
public class CarPaymentVO {
    private Long id;
    private String tradeNo;
    private String channel;
    private String paymentEnvironment;
    private Long amountCents;
    private String status;
    private LocalDateTime paidTime;
    private LocalDateTime refundedTime;
    private LocalDateTime createTime;
}
