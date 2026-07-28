package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 购车支付流水。
 *
 * <p>支付渠道交易与 car_order 分表保存：订单表保留“是否已收款、是否可交付”的业务事实，
 * 本表保存可重试、可退款、可审计的渠道事实，避免渠道字段污染主订单且避免产生第二份订单金额。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_payment")
public class CarPayment extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long carOrderId;

    private String orderNo;

    private String tradeNo;

    private String channel;

    private String paymentEnvironment;

    /** 支付金额，单位：分；创建后不允许由客户端修改。 */
    private Long amountCents;

    private String status;

    private LocalDateTime paidTime;

    private LocalDateTime refundedTime;

    private String requestPayload;

    private String responsePayload;
}
