package com.ruoyi.server.entity.vo;

import lombok.Data;
import java.time.LocalDateTime;

/** 支付交易原始数据返回对象；金额维持分单位。 */
@Data
public class PaymentTransactionVO {
    private Long id;
    private String tradeNo;
    private String bizType;
    private Long bizId;
    private String bizNo;
    private String paymentMethod;
    private String paymentEnvironment;
    private Long amountCents;
    private String status;
    private LocalDateTime paidTime;
    private LocalDateTime refundedTime;
    private String provider;
    private Object orderInfo;
    private LocalDateTime expireAt;
    private Boolean businessSettled;
}
