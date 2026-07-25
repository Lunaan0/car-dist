package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.dto.AppFinanceDetailQueryDTO;

import java.util.List;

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
    List<DistFinanceLedger> getCore(Long managerUserId);

    /**
     * 查询门店本月收益趋势（按日）。
     *
     * @param managerUserId 店长用户ID
     * @return 本月每天的收益金额列表，按日期升序排列
     */
    List<DistFinanceLedger> getTrend(Long managerUserId);

    /**
     * 查询门店近期收益概览列表。
     *
     * @param managerUserId 店长用户ID
     * @return 最近几天的收益汇总列表，按日期降序排列
     */
    List<DistFinanceLedger> getRecentIncome(Long managerUserId);

    List<DistFinanceLedger> getDetail(Long managerUserId, AppFinanceDetailQueryDTO queryDTO);

    /**
     * 按收益明细页面当前筛选条件生成导出行。
     *
     * <p>数据范围必须与 {@link #getDetail(Long, AppFinanceDetailQueryDTO)} 完全一致，
     * 防止页面展示和导出结果因筛选口径不同而产生对账差异。</p>
     *
     * @param managerUserId 当前店长用户 ID
     * @param queryDTO 页面筛选条件
     * @return Excel 导出行
     */
    List<DistFinanceLedger> listDetailExport(Long managerUserId, AppFinanceDetailQueryDTO queryDTO);
}
