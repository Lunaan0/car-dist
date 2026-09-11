package com.ruoyi.backend.entity.dto;

import lombok.Data;

@Data
public class OrderPageDTO
{
    private Integer pageNum;
    private Integer pageSize;
    private String orderNo;
    private String orderType;
    private String orderStatus;
    private String customerName;
    private String customerPhone;
    /** 后台可见性：0 显示，1 已隐藏；默认只看显示订单。 */
    private String adminDeleted = "0";
}
