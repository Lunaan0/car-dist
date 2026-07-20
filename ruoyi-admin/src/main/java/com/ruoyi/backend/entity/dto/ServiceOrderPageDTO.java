package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 服务订单中心查询条件。 */
@Data
public class ServiceOrderPageDTO {
    private Integer pageNum = 1;
    private Integer pageSize = 10;
    /** accessory、charging、maintenance、rescue。 */
    private String orderType;
    private String orderNo;
    private Long userId;
    private String orderStatus;
}
