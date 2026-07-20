package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.entity.domain.DistAccessoryOrderItem;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Date;
import java.util.List;

/** 业务员端配件订单业务字段，不返回个人归属和审计字段。 */
@Data
@Builder
public class SalesmanAccessoryOrderVO {
    private Long id;
    private String orderNo;
    private Integer orderStatus;
    private Integer payType;
    private BigDecimal totalAmount;
    private BigDecimal discountAmount;
    private BigDecimal payAmount;
    private String receiverName;
    private String receiverPhone;
    private String receiverAddress;
    private Date createTime;
    private LocalDateTime paidAt;
    private LocalDateTime shippedAt;
    private LocalDateTime installedAt;
    private LocalDateTime completedAt;
    @Builder.Default
    private List<DistAccessoryOrderItem> items = Collections.emptyList();
}
