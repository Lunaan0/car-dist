package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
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

    /**
     * 查询当前店长所属门店的原始实体数据。
     *
     * @param managerUserId 店长用户ID
     * @return dist_store 表对应的实体字段
     */
    DistStore getStoreDetail(Long managerUserId);

    /**
     * 修改当前店长所属门店的基础信息。
     *
     * @param managerUserId 店长用户ID
     * @param store         前端提交的门店字段，仅 storeName/location/remark 会被写入
     */
    void updateStoreDetail(Long managerUserId, DistStore store);

    List<AppStoreEmployeeVO> listEmployees(Long managerUserId);

    /**
     * 查询当前门店销售成员的原始实体列表。
     *
     * @param managerUserId 店长用户ID
     * @return dist_user 表对应的实体字段列表
     */
    List<DistUser> listStoreMembers(Long managerUserId);

    AppStoreEmployeeOverviewVO getEmployeeOverview(Long managerUserId);

    AppStoreEmployeeVO getEmployee(Long managerUserId, Long employeeUserId);

    /**
     * 查询当前门店指定销售成员的原始实体数据。
     *
     * @param managerUserId 店长用户ID
     * @param memberUserId  门店成员分销用户ID
     * @return dist_user 表对应的实体字段
     */
    DistUser getStoreMember(Long managerUserId, Long memberUserId);

    /**
     * 查询门店本月人员业绩排名 TOP5。
     *
     * @param managerUserId 店长用户ID
     * @return 按成交订单数降序排列的前5名员工业绩列表
     */
    List<AppStorePerformanceRankVO> getPerformanceRank(Long managerUserId);
}
