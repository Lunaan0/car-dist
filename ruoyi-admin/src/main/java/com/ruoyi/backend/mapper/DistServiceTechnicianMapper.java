package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.vo.ServiceTechnicianPerformanceVO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface DistServiceTechnicianMapper extends BaseMapper<DistServiceTechnician> {

    /**
     * Locks the technician row before deciding whether another rescue order can be assigned.
     * The lock serializes all assignment paths for the same technician inside one database transaction.
     */
    @Select("SELECT id FROM dist_service_technician WHERE id = #{technicianId} AND del_flag = '0' FOR UPDATE")
    Long lockTechnicianForRescue(@Param("technicianId") Long technicianId);

    /**
     * Aggregates live display metrics from source orders rather than stale
     * denormalized fields. Accessory orders count as services but have no review score.
     */
    @Select("SELECT "
        + "(SELECT COUNT(*) FROM dist_rescue_order WHERE technician_id = #{technicianId} "
        + "AND del_flag = '0' AND order_status = '3') "
        + "+ (SELECT COUNT(*) FROM dist_maintenance_order WHERE technician_id = #{technicianId} "
        + "AND del_flag = '0' AND order_status = '3') "
        + "+ (SELECT COUNT(*) FROM dist_accessory_order WHERE technician_id = #{technicianId} "
        + "AND del_flag = '0' AND order_status = 3) AS service_count, "
        + "COALESCE((SELECT AVG(review_score) FROM ("
        + "SELECT review_score FROM dist_rescue_order WHERE technician_id = #{technicianId} "
        + "AND del_flag = '0' AND order_status = '3' AND reviewed = '1' "
        + "AND (review_deleted IS NULL OR review_deleted = '0') AND review_score BETWEEN 1 AND 5 "
        + "UNION ALL "
        + "SELECT review_score FROM dist_maintenance_order WHERE technician_id = #{technicianId} "
        + "AND del_flag = '0' AND order_status = '3' AND reviewed = '1' "
        + "AND (review_deleted IS NULL OR review_deleted = '0') AND review_score BETWEEN 1 AND 5"
        + ") AS valid_reviews), 0) AS rating")
    ServiceTechnicianPerformanceVO selectLivePerformance(@Param("technicianId") Long technicianId);
}
