package com.ruoyi.server.entity.vo;

import com.ruoyi.common.annotation.Excel;
import lombok.Data;

import java.math.BigDecimal;

/** 店面 Tab 的门店经营聚合行。 */
@Data
public class DistReportStoreRowVO {
    @Excel(name = "门店名称")
    private String storeName;
    @Excel(name = "省份")
    private String provinceName;
    @Excel(name = "城市")
    private String cityName;
    @Excel(name = "区县")
    private String districtName;
    @Excel(name = "门店状态")
    private String status;
    @Excel(name = "合同状态")
    private String contractStatus;
    @Excel(name = "订单数")
    private Long orderCount;
    @Excel(name = "成交金额(元)")
    private BigDecimal salesAmount;
    @Excel(name = "提车数")
    private Long deliveredCount;
    @Excel(name = "新增日期")
    private String createDate;
    private Long managerCount;
}
