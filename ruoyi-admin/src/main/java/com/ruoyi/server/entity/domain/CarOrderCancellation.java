package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;

/** 一张购车订单只允许取消一次；申请金额和原支付 ID 快照不随退款重试改变。 */
@Data
@TableName("car_order_cancellation")
public class CarOrderCancellation {
    @TableId(type = IdType.AUTO) private Long id;
    private Long orderId;
    private Long applicantUserId;
    private String reason;
    private String paymentIdsJson;
    private Long initialAmountCents;
    private Long totalAmountCents;
    private Long refundedAmountCents;
    private String refundStatus;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
