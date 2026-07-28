package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 购车支付退款流水。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_payment_refund")
public class CarPaymentRefund extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long paymentId;

    private String refundNo;

    /** 退款金额，单位：分。当前购车款仅支持整单退款，防止部分退款后订单可交付金额不明确。 */
    private Long amountCents;

    private String status;

    private String reason;
}
