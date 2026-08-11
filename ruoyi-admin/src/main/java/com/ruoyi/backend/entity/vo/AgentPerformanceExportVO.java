package com.ruoyi.backend.entity.vo;

import com.ruoyi.common.annotation.Excel;
import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 代理员业绩报表导出行。
 *
 * <p>汇总指标和趋势明细使用同一张扁平表，便于用户在 Excel 中继续筛选、统计，
 * 同时保证导出数据直接复用页面查询口径，不单独维护第二套统计逻辑。</p>
 */
@Data
@AllArgsConstructor
public class AgentPerformanceExportVO {

    @Excel(name = "数据分区", width = 16)
    private String section;

    @Excel(name = "指标", width = 20)
    private String metric;

    @Excel(name = "统计开始日期", width = 16)
    private String periodStart;

    @Excel(name = "统计结束日期", width = 16)
    private String periodEnd;

    @Excel(name = "分桶开始", width = 22)
    private String bucketStart;

    @Excel(name = "分桶结束（不含）", width = 22)
    private String bucketEndExclusive;

    @Excel(name = "数值", width = 18)
    private String value;

    @Excel(name = "单位", width = 12)
    private String unit;
}
