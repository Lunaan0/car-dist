package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.enums.CarOrderCurrentStep;
import com.ruoyi.backend.enums.CarOrderStatus;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Date;

/** 业务员端购车订单列表与详情共用的业务字段。 */
@Data
@Builder
public class SalesmanCarOrderVO {
    private Long id;
    private String orderNo;
    private String customerName;
    private String customerPhone;
    private Long variantId;
    private String variantName;
    private CarOrderStatus orderStatus;
    private CarOrderCurrentStep currentStep;
    private Long totalAmount;
    private Date createTime;
    private LocalDateTime orderPaidTime;
    private LocalDateTime deliveredTime;
}
