package com.ruoyi.backend.mapper;

import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * <p>
 * 救援订单 Mapper 接口
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
public interface DistRescueOrderMapper extends BaseMapper<DistRescueOrder> {

    /** 统计已指派给技师、仍等待技师确认的救援订单。 */
    @Select("SELECT COUNT(*) FROM dist_rescue_order "
        + "WHERE technician_id = #{technicianId} AND order_status = '0' AND del_flag = '0'")
    long countPendingTechnicianConfirmation(@Param("technicianId") Long technicianId);
}
