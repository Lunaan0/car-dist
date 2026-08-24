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
}
