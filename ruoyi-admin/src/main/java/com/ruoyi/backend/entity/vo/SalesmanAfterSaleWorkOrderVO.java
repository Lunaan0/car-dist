package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 业务员端道路救援与上门维保统一工单展示模型。 */
@Data
public class SalesmanAfterSaleWorkOrderVO {
    private Long id;
    private String orderType;
    private String orderNo;
    private String status;
    private String rawStatus;
    private String serviceName;
    private String customerName;
    private String customerPhone;
    private String carName;
    private LocalDateTime createTime;
    private BigDecimal distance;
    private String address;
    private String content;
    private LocalDate appointmentDate;
    private String appointmentTime;
    private Integer estimatedDuration;
    private BigDecimal totalAmount;
    private String payStatus;
    private LocalDateTime finishTime;
    private String completionImages;
}
