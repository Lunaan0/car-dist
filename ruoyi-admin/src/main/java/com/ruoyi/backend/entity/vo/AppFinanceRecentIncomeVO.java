package com.ruoyi.backend.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 门店端财务中心近期收益概览列表。
 *
 * <p>对应财务中心页面"近期收益概览"模块，按日聚合展示最近几天的收益汇总，
 * 每条记录包含日期、收益类型标签和当日总金额。金额统一使用分返回。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AppFinanceRecentIncomeVO {

    /** 近期收益列表，按日期降序排列 */
    private List<RecentIncomeItem> items;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RecentIncomeItem {

        /** 日期文本，如"今天"、"昨天"、"05-29 星期三" */
        private String dateText;

        /** 收益类型标签，如"订单收入"、"佣金收入" */
        private String incomeTypeLabel;

        /** 当日该类型收益金额（分） */
        private Long amountCents;
    }
}
