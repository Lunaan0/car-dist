package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.vo.ServiceTechnicianPerformanceVO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface DistServiceTechnicianMapper extends BaseMapper<DistServiceTechnician> {

    /**
     * Locks the technician row before deciding whether another rescue order can be assigned.
     * The lock serializes all assignment paths for the same technician inside one database transaction.
     */
    @Select("SELECT id FROM dist_service_technician WHERE id = #{technicianId} AND del_flag = '0' FOR UPDATE")
    Long lockTechnicianForRescue(@Param("technicianId") Long technicianId);

    /**
     * 正式派单前锁定完整技师档案。技师审核、技能接单状态变更使用同一行作为串行化点，
     * 因而锁内复核通过后，资格不会在订单条件更新前被并发撤销。
     */
    @Select("SELECT * FROM dist_service_technician WHERE id = #{technicianId} AND del_flag = '0' FOR UPDATE")
    DistServiceTechnician selectForAssignmentUpdate(@Param("technicianId") Long technicianId);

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

    /**
     * 读取可派单技师并在同一条 SQL 中聚合实时评分和已完成服务数。
     * 技师档案中的 rating/service_count 仅作历史兼容字段，不能用于评分优先级判断。
     */
    @Select("SELECT t.* FROM dist_service_technician t "
        + "LEFT JOIN ("
        + "SELECT technician_id, AVG(review_score) AS rating FROM ("
        + "SELECT technician_id, review_score FROM dist_rescue_order "
        + "WHERE del_flag = '0' AND order_status = '3' AND reviewed = '1' "
        + "AND (review_deleted IS NULL OR review_deleted = '0') AND review_score BETWEEN 1 AND 5 "
        + "UNION ALL "
        + "SELECT technician_id, review_score FROM dist_maintenance_order "
        + "WHERE del_flag = '0' AND order_status = '3' AND reviewed = '1' "
        + "AND (review_deleted IS NULL OR review_deleted = '0') AND review_score BETWEEN 1 AND 5"
        + ") valid_reviews GROUP BY technician_id"
        + ") r ON r.technician_id = t.id "
        + "LEFT JOIN ("
        + "SELECT technician_id, COUNT(*) AS service_count FROM ("
        + "SELECT technician_id FROM dist_rescue_order WHERE del_flag = '0' AND order_status = '3' "
        + "UNION ALL SELECT technician_id FROM dist_maintenance_order WHERE del_flag = '0' AND order_status = '3' "
        + "UNION ALL SELECT technician_id FROM dist_accessory_order WHERE del_flag = '0' AND order_status = 3"
        + ") completed_services GROUP BY technician_id"
        + ") c ON c.technician_id = t.id "
        + "WHERE t.del_flag = '0' AND t.audit_status = 'APPROVED' AND t.service_status = 'AVAILABLE' "
        + "AND FIND_IN_SET(#{serviceType}, t.service_types) "
        + "ORDER BY COALESCE(r.rating, 0) DESC, COALESCE(c.service_count, 0) ASC, t.id ASC")
    List<DistServiceTechnician> selectAssignableWithLivePerformance(@Param("serviceType") String serviceType);
}
