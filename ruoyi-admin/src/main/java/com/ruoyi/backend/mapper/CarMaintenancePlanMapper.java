package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarMaintenancePlan;
import com.ruoyi.backend.entity.dto.CarMaintenancePlanQueryDTO;
import com.ruoyi.backend.entity.vo.AppVehicleMaintenancePlanVO;
import com.ruoyi.backend.entity.vo.CarMaintenancePlanVO;
import com.ruoyi.backend.entity.vo.CarMaintenanceReminderRecordVO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface CarMaintenancePlanMapper extends BaseMapper<CarMaintenancePlan> {
    IPage<CarMaintenancePlanVO> selectManagePage(Page<CarMaintenancePlanVO> page,
                                                  @Param("query") CarMaintenancePlanQueryDTO query);

    CarMaintenancePlanVO selectManageDetail(@Param("id") Long id);

    List<AppVehicleMaintenancePlanVO> selectOwnerPlans(@Param("userId") Long userId);

    IPage<CarMaintenanceReminderRecordVO> selectReminderRecordPage(Page<CarMaintenanceReminderRecordVO> page);

    List<CarMaintenancePlanVO> selectAutoReminderCandidates(@Param("userId") Long userId,
                                                             @Param("limit") Integer limit);

    @Select("SELECT * FROM car_maintenance_plan WHERE id = #{id} FOR UPDATE")
    CarMaintenancePlan selectByIdForUpdate(@Param("id") Long id);
}
