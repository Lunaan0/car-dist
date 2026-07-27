package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarOrderLicense;
import com.ruoyi.backend.entity.vo.CarOrderLicenseDetailVO;
import com.ruoyi.backend.entity.vo.CarOrderLicensePageVO;
import com.ruoyi.backend.entity.vo.CarOrderLicenseStatisticsVO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import com.ruoyi.backend.service.DepartmentTaskScopePolicy;

/** 牌证工单读模型与持久化入口。 */
public interface CarOrderLicenseMapper extends BaseMapper<CarOrderLicense> {

    IPage<CarOrderLicensePageVO> selectManagePage(Page<CarOrderLicensePageVO> page,
                                                   @Param("status") String status,
                                                   @Param("orderNo") String orderNo,
                                                   @Param("keyword") String keyword,
                                                   @Param("handlerSysUserId") Long handlerSysUserId,
                                                   @Param("departmentScope") DepartmentTaskScopePolicy.Scope departmentScope);

    CarOrderLicenseDetailVO selectManageDetail(@Param("id") Long id,
                                                @Param("departmentScope") DepartmentTaskScopePolicy.Scope departmentScope);

    CarOrderLicenseStatisticsVO selectStatistics(@Param("departmentScope") DepartmentTaskScopePolicy.Scope departmentScope);
}
