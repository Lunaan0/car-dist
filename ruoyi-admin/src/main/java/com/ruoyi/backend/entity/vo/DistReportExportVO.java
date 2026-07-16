package com.ruoyi.backend.entity.vo;

import com.ruoyi.common.annotation.Excel;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class DistReportExportVO {

    @Excel(name = "筛选范围", width = 40)
    private String filterSummary;

    @Excel(name = "统计日期")
    private String statDate;

    @Excel(name = "新车销量")
    private Long newCarSalesCount;

    @Excel(name = "新车销售额(元)")
    private BigDecimal newCarSalesAmount;

    @Excel(name = "金融单数")
    private Long financeOrderCount;

    @Excel(name = "金融贷款额(元)")
    private BigDecimal financeLoanAmount;

    @Excel(name = "保险录入数")
    private Long insuranceRecordCount;

    private BigDecimal insurancePremiumAmount;

    @Excel(name = "上牌审核数")
    private Long licenseAuditCount;

    @Excel(name = "配件订单数")
    private Long accessoryOrderCount;

    @Excel(name = "配件销售件数")
    private Long accessorySalesUnits;

    @Excel(name = "配件销售额(元)")
    private BigDecimal accessorySalesAmount;

    @Excel(name = "充电订单数")
    private Long chargingOrderCount;

    @Excel(name = "充电收益(元)")
    private BigDecimal chargingRevenue;

    @Excel(name = "充电电量(kWh)")
    private BigDecimal chargingElectricityKwh;

    @Excel(name = "售后工单数")
    private Long afterSaleOrderCount;

    @Excel(name = "售后收益(元)")
    private BigDecimal afterSaleRevenue;

    @Excel(name = "转介绍记录数")
    private Long referralRecordCount;

    @Excel(name = "转介绍成交数")
    private Long referralCompletedCount;

    @Excel(name = "转介绍奖励额(元)")
    private BigDecimal referralRewardAmount;

    @Excel(name = "佣金总支出(元)")
    private BigDecimal commissionExpenseTotal;

    @Excel(name = "待结佣金(元)")
    private BigDecimal commissionPendingAmount;

    @Excel(name = "已结佣金(元)")
    private BigDecimal commissionSettledAmount;

    @Excel(name = "股权赠送笔数")
    private Long equityGrantCount;

    @Excel(name = "股权额度")
    private BigDecimal equityGrantAmount;

    @Excel(name = "期权额度")
    private BigDecimal optionGrantAmount;

    @Excel(name = "赠送份额")
    private BigDecimal shareGrantQuantity;
}
