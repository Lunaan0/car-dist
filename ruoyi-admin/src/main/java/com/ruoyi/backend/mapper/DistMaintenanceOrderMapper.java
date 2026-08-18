package com.ruoyi.backend.mapper;

import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * <p>
 * 上门维保预约订单 Mapper 接口
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
public interface DistMaintenanceOrderMapper extends BaseMapper<DistMaintenanceOrder> {

    /** 统计已指派给技师、仍等待技师确认的维保订单。 */
    @Select("SELECT COUNT(*) FROM dist_maintenance_order "
        + "WHERE technician_id = #{technicianId} AND order_status = '0' AND del_flag = '0'")
    long countPendingTechnicianConfirmation(@Param("technicianId") Long technicianId);

    /**
     * 锁定维保订单，序列化预约改期与订单状态推进。
     * 调用方必须处于事务中，行锁才会一直保持到业务操作提交或回滚。
     */
    @Select("SELECT * FROM dist_maintenance_order WHERE id = #{id} FOR UPDATE")
    DistMaintenanceOrder selectByIdForUpdate(@Param("id") Long id);
}
