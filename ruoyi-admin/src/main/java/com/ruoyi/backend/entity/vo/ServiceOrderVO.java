package com.ruoyi.backend.entity.vo;

import lombok.Data;
import java.math.BigDecimal;
import java.util.Date;

/** 后台服务订单中心的统一行数据，保留各业务订单的原始状态编码。 */
@Data
public class ServiceOrderVO {
    private Long id;
    private String orderType;
    private String orderNo;
    private Long userId;
    private String orderStatus;
    private String payStatus;
    private BigDecimal totalAmount;
    private Date createTime;
    private String contactName;
    private String contactPhone;
    private String summary;
}
