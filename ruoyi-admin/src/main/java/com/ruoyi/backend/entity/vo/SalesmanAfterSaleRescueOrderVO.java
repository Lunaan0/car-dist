package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 业务员售后跟进时可见的救援执行单原始字段。
 *
 * <p>仅保留履约和支付事实，不下发客户位置、地址、联系方式、技师、门店和服务技能等执行侧内部数据。</p>
 */
@Data
public class SalesmanAfterSaleRescueOrderVO {

    private Long id;
    private String orderNo;
    private String serviceName;
    private String faultDesc;
    private Integer estimatedArrivalMin;
    private BigDecimal totalAmount;
    private String orderStatus;
    private String payStatus;
    private String payWay;
    private LocalDateTime paidTime;
    private String cancelReason;
    private LocalDateTime finishTime;
}
