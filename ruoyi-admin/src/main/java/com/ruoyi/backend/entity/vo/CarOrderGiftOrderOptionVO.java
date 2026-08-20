package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 礼品登记页面可选择的购车订单。 */
@Data
public class CarOrderGiftOrderOptionVO {
    private Long id;
    private String orderNo;
    private String customerName;
    private String customerPhone;
    private String orderStatus;
    private Long storeId;
    private String storeName;
}
