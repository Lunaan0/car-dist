package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 通用收款交易流水。
 *
 * <p>业务单据只保存其自身流程状态，本表保存每一次渠道尝试、支付方式和渠道结果。金额在创建时由
 * 服务端业务适配器快照写入，客户端不能传入或修改。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("payment_transaction")
public class PaymentTransaction extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String tradeNo;
    private String bizType;
    private Long bizId;
    private String bizNo;
    private Long payerUserId;
    private String paymentMethod;
    private String paymentEnvironment;
    private Long amountCents;
    private String status;
    private LocalDateTime paidTime;
    private LocalDateTime refundedTime;
    private String requestPayload;
    private String responsePayload;
    /** 配置版本和主体快照固定后，默认商户切换不能改变旧单查询/退款的身份。 */
    private String channelProfileId;
    private String merchantIdSnapshot;
    private String appIdSnapshot;
    private String channelTradeNo;
    private String channelLaunchPayload;
    private LocalDateTime expiresAt;
    private String channelLeaseToken;
    private LocalDateTime channelLeaseUntil;
    private String channelLastError;
    private LocalDateTime lastQueryTime;
    private Boolean businessSettled;
}
