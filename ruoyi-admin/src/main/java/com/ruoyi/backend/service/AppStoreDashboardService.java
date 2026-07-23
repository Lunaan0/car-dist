package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.AppStoreDashboardVO;
import com.ruoyi.backend.entity.vo.AppStoreEmployeeVO;
import com.ruoyi.backend.entity.vo.AppStoreEmployeeOverviewVO;

import java.util.List;

/** 面向店长的门店经营数据服务。 */
public interface AppStoreDashboardService {

    AppStoreDashboardVO getHome(Long managerUserId);

    List<AppStoreEmployeeVO> listEmployees(Long managerUserId);

    AppStoreEmployeeOverviewVO getEmployeeOverview(Long managerUserId);

    AppStoreEmployeeVO getEmployee(Long managerUserId, Long employeeUserId);
}
