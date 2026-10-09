package com.ruoyi.server.entity.dto;

import lombok.Data;

import java.util.List;

@Data
public class OrderPageDTO
{
    private Integer pageNum;
    private Integer pageSize;
    private String orderNo;
    private String orderType;
    /** 可按多个订单类型组合查询，优先于单个订单类型筛选。 */
    private List<String> orderTypes;
    private String orderStatus;
    private String customerName;
    private String customerPhone;
    /** 后台可见性：0 显示，1 已隐藏；默认只看显示订单。 */
    private String adminDeleted = "0";
}
