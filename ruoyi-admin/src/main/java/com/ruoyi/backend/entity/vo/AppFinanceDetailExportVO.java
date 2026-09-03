package com.ruoyi.backend.entity.vo;

import com.ruoyi.common.annotation.Excel;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 门店端收益明细导出行。
 *
 * <p>页面接口继续返回原始台账字段；该对象只用于生成 Excel，
 * 将台账类型、结算状态和分单位金额转换为报表可直接阅读的列。</p>
 */
@Data
public class AppFinanceDetailExportVO {

    @Excel(name = "发生时间", width = 20, dateFormat = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime occurredTime;

    @Excel(name = "收支类型", width = 18)
    private String ledgerTypeName;

    @Excel(name = "关联单据号", width = 24)
    private String sourceNo;

    @Excel(name = "台账编号", width = 24)
    private String ledgerNo;

    @Excel(name = "记录来源", width = 14)
    private String recordSourceName;

    @Excel(name = "金额（元）", width = 16)
    private BigDecimal amount;

    @Excel(name = "税前金额（元）", width = 16)
    private BigDecimal grossAmount;

    @Excel(name = "扣税金额（元）", width = 16)
    private BigDecimal taxAmount;

    @Excel(name = "审核后金额（元）", width = 16)
    private BigDecimal netAmount;

    @Excel(name = "结算状态", width = 14)
    private String ledgerStatusName;
}
