package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.AppFinanceCoreVO;
import com.ruoyi.backend.entity.vo.AppFinanceTrendVO;
import com.ruoyi.backend.entity.vo.AppFinanceRecentIncomeVO;

/**
 * 门店端财务中心数据服务。
 *
 * <p>为门店店长提供财务中心页面所需的三类独立数据：核心指标、本月收益趋势、近期收益概览。
 * 所有查询均基于当前店长所属门店的财务台账，金额统一使用分返回。</p>
 */
public interface AppFinanceService {

    /**
     * 查询门店财务核心数据。
     *
     * @param managerUserId 店长用户ID
     * @return 包含门店总收益、本月佣金、待结算金额、已结算金额的核心指标
     */
    AppFinanceCoreVO getCore(Long managerUserId);

    /**
     * 查询门店本月收益趋势（按日）。
     *
     * @param managerUserId 店长用户ID
     * @return 本月每天的收益金额列表，按日期升序排列
     */
    AppFinanceTrendVO getTrend(Long managerUserId);

    /**
     * 查询门店近期收益概览列表。
     *
     * @param managerUserId 店长用户ID
     * @return 最近几天的收益汇总列表，按日期降序排列
     */
    AppFinanceRecentIncomeVO getRecentIncome(Long managerUserId);
}
