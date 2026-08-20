package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarMaintenancePlan;
import com.ruoyi.backend.entity.dto.CarMaintenancePlanQueryDTO;
import com.ruoyi.backend.entity.vo.AppVehicleMaintenancePlanVO;
import com.ruoyi.backend.entity.vo.CarMaintenancePlanVO;
import com.ruoyi.backend.entity.vo.CarMaintenanceReminderRecordVO;
import com.ruoyi.backend.entity.vo.AppStoreMaintenanceReminderSummaryVO;
import com.ruoyi.backend.entity.vo.AppStoreMaintenanceReminderVO;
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

    /** 查询当前店长所属门店的保养提醒分组统计。 */
    AppStoreMaintenanceReminderSummaryVO selectStoreMaintenanceReminderSummary(@Param("storeId") Long storeId);

    /** 按剩余保养里程区间分页查询门店待跟进车辆。 */
    IPage<AppStoreMaintenanceReminderVO> selectStoreMaintenanceReminderPage(
        Page<AppStoreMaintenanceReminderVO> page,
        @Param("storeId") Long storeId,
        @Param("mileageRange") String mileageRange);

    @Select("SELECT * FROM car_maintenance_plan WHERE id = #{id} FOR UPDATE")
    CarMaintenancePlan selectByIdForUpdate(@Param("id") Long id);
}
