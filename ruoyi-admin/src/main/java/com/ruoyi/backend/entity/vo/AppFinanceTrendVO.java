package com.ruoyi.backend.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 门店端财务中心收益趋势数据。
 *
 * <p>对应财务中心页面"收益趋势(本月)"折线图，按日展示本月每天的收益金额。
 * 金额统一使用分返回。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AppFinanceTrendVO {

    /** 趋势图数据点，按日期升序排列 */
    private List<TrendItem> items;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TrendItem {

        /** 日期，格式 MM-dd */
        private String date;

        /** 当日收益金额（分），含所有已入账且未冲正的台账 */
        private Long amountCents;
    }
}
