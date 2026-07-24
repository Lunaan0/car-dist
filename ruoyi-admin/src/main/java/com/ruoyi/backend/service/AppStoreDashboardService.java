package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.AppStoreDashboardVO;
import com.ruoyi.backend.entity.vo.AppStoreEmployeeVO;
import com.ruoyi.backend.entity.vo.AppStoreEmployeeOverviewVO;
import com.ruoyi.backend.entity.vo.AppStorePerformanceRankVO;

import java.util.List;

/** 面向店长的门店经营数据服务。 */
public interface AppStoreDashboardService {

    /**
     * 查询门店工作台数据。
     *
     * @param managerUserId 店长用户ID
     * @param period        统计周期：today-今日, yesterday-昨日, week-本周, month-上月；默认 today
     */
    AppStoreDashboardVO getHome(Long managerUserId, String period);

    List<AppStoreEmployeeVO> listEmployees(Long managerUserId);

    AppStoreEmployeeOverviewVO getEmployeeOverview(Long managerUserId);

    AppStoreEmployeeVO getEmployee(Long managerUserId, Long employeeUserId);

    /**
     * 查询门店本月人员业绩排名 TOP5。
     *
     * @param managerUserId 店长用户ID
     * @return 按成交订单数降序排列的前5名员工业绩列表
     */
    List<AppStorePerformanceRankVO> getPerformanceRank(Long managerUserId);
}
