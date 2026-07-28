package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 通用收款退款流水。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("payment_refund")
public class PaymentRefund extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long transactionId;
    private String refundNo;
    private Long amountCents;
    private String status;
    private String reason;
}
