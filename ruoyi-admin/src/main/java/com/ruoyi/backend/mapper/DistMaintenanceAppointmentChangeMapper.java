package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.domain.DistMaintenanceAppointmentChange;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 上门维保预约改期 Mapper。 */
public interface DistMaintenanceAppointmentChangeMapper extends BaseMapper<DistMaintenanceAppointmentChange> {

    /**
     * 车主只需要处理技师发起的申请。订单状态也在查询时校验，避免订单已推进或终止、
     * 但定时失效任务尚未更新申请终态的短暂窗口仍显示待办。
     */
    @Select("SELECT COUNT(*) FROM dist_maintenance_appointment_change change_record "
        + "INNER JOIN dist_maintenance_order orders ON orders.id = change_record.order_id "
        + "WHERE orders.user_id = #{userId} AND orders.order_status = '1' AND orders.del_flag = '0' "
        + "AND change_record.proposer_role = 'TECHNICIAN' "
        + "AND change_record.change_status = 'PENDING' AND change_record.active_marker = 1 "
        + "AND change_record.expire_time > NOW()")
    long countPendingForOwner(@Param("userId") Long userId);

    /** 技师只需要处理车主发起、且属于本人已接单维保订单的有效申请。 */
    @Select("SELECT COUNT(*) FROM dist_maintenance_appointment_change change_record "
        + "INNER JOIN dist_maintenance_order orders ON orders.id = change_record.order_id "
        + "WHERE orders.technician_id = #{technicianId} AND orders.order_status = '1' AND orders.del_flag = '0' "
        + "AND change_record.proposer_role = 'OWNER' "
        + "AND change_record.change_status = 'PENDING' AND change_record.active_marker = 1 "
        + "AND change_record.expire_time > NOW()")
    long countPendingForTechnician(@Param("technicianId") Long technicianId);
}
