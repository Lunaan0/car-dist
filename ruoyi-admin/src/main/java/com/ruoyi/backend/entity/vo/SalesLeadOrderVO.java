package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 线索详情中的订单原始字段，金额单位为分。 */
@Data
public class SalesLeadOrderVO {
    private Long orderId;
    private String orderType;
    private String orderNo;
    private String orderStatus;
    private Long totalAmountCents;
    private LocalDateTime orderTime;
}
