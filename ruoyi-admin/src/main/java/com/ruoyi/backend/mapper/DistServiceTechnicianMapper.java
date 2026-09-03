package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.vo.ServiceTechnicianPerformanceVO;
import com.ruoyi.backend.entity.vo.ServiceTechnicianOrderVO;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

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

    /** 技师评分累计与人工调整共用同一把行锁，避免并发评价覆盖人工调整结果。 */
    @Select("SELECT * FROM dist_service_technician WHERE id = #{technicianId} AND del_flag = '0' FOR UPDATE")
    DistServiceTechnician selectForRatingUpdate(@Param("technicianId") Long technicianId);

    /** 人工调整累计服务数时锁定完整技师档案，和完成事件重算串行化。 */
    @Select("SELECT * FROM dist_service_technician WHERE id = #{technicianId} AND del_flag = '0' FOR UPDATE")
    DistServiceTechnician selectForServiceCountUpdate(@Param("technicianId") Long technicianId);

    /** 三类已完成订单的事实总数；人工调整只通过技师档案偏移量影响总数。 */
    @Select("SELECT "
        + "(SELECT COUNT(*) FROM dist_rescue_order WHERE technician_id = #{technicianId} AND del_flag = '0' AND order_status = '3') "
        + "+ (SELECT COUNT(*) FROM dist_maintenance_order WHERE technician_id = #{technicianId} AND del_flag = '0' AND order_status = '3') "
        + "+ (SELECT COUNT(*) FROM dist_accessory_order WHERE technician_id = #{technicianId} AND del_flag = '0' AND order_status = 3)")
    Integer selectCompletedServiceCount(@Param("technicianId") Long technicianId);

    /** 技师详情内的维保、救援订单统一分页查询，SQL 定义在 mapper XML 中。 */
    IPage<ServiceTechnicianOrderVO> selectTechnicianOrderPage(Page<ServiceTechnicianOrderVO> page,
                                                               @Param("technicianId") Long technicianId,
                                                               @Param("orderType") String orderType,
                                                               @Param("orderStatus") String orderStatus,
                                                               @Param("reviewStatus") String reviewStatus,
                                                               @Param("score") Integer score);

    /**
     * 服务次数实时从订单表聚合；评分读取技师档案中的并发安全聚合值，
     * 以便人工评分调整和后续评价累计都能进入派单优先级。
     */
    @Select("SELECT "
        + "GREATEST(0, COALESCE((SELECT service_count_adjustment_offset FROM dist_service_technician WHERE id = #{technicianId} AND del_flag = '0'), 0) "
        + "+ (SELECT COUNT(*) FROM dist_rescue_order WHERE technician_id = #{technicianId} "
        + "AND del_flag = '0' AND order_status = '3') "
        + "+ (SELECT COUNT(*) FROM dist_maintenance_order WHERE technician_id = #{technicianId} "
        + "AND del_flag = '0' AND order_status = '3') "
        + "+ (SELECT COUNT(*) FROM dist_accessory_order WHERE technician_id = #{technicianId} "
        + "AND del_flag = '0' AND order_status = 3)) AS service_count, "
        + "(SELECT COUNT(*) FROM dist_rescue_order WHERE technician_id = #{technicianId} AND del_flag = '0' "
        + "AND order_status = '3') AS rescue_count, "
        + "(SELECT COUNT(*) FROM dist_maintenance_order WHERE technician_id = #{technicianId} AND del_flag = '0' "
        + "AND order_status = '3') AS maintenance_count, "
        + "(SELECT COUNT(*) FROM dist_rescue_order WHERE technician_id = #{technicianId} AND del_flag = '0' "
        + "AND order_status = '3' AND reviewed = '1' AND COALESCE(review_deleted, '0') = '0' "
        + "AND review_score BETWEEN 1 AND 5) "
        + "+ (SELECT COUNT(*) FROM dist_maintenance_order WHERE technician_id = #{technicianId} AND del_flag = '0' "
        + "AND order_status = '3' AND reviewed = '1' AND COALESCE(review_deleted, '0') = '0' "
        + "AND review_score BETWEEN 1 AND 5) AS review_count, "
        + "COALESCE((SELECT rating FROM dist_service_technician WHERE id = #{technicianId} AND del_flag = '0'), 0) AS rating")
    ServiceTechnicianPerformanceVO selectLivePerformance(@Param("technicianId") Long technicianId);

    /** 按三类订单事实重算档案计数；重复执行不会重复累加。 */
    @Update("UPDATE dist_service_technician t SET "
        + "service_count = GREATEST(0, COALESCE(t.service_count_adjustment_offset, 0) + "
        + "(SELECT COUNT(*) FROM dist_rescue_order WHERE technician_id = #{technicianId} AND del_flag = '0' AND order_status = '3') "
        + "+ (SELECT COUNT(*) FROM dist_maintenance_order WHERE technician_id = #{technicianId} AND del_flag = '0' AND order_status = '3') "
        + "+ (SELECT COUNT(*) FROM dist_accessory_order WHERE technician_id = #{technicianId} AND del_flag = '0' AND order_status = 3)), "
        + "rescue_count = (SELECT COUNT(*) FROM dist_rescue_order WHERE technician_id = #{technicianId} AND del_flag = '0' AND order_status = '3'), "
        + "maintenance_count = (SELECT COUNT(*) FROM dist_maintenance_order WHERE technician_id = #{technicianId} AND del_flag = '0' AND order_status = '3') "
        + "WHERE t.id = #{technicianId} AND t.del_flag = '0'")
    int refreshServiceCounts(@Param("technicianId") Long technicianId);

    /**
     * 读取可派单技师并按当前评分聚合值、已完成服务数排序。
     * 服务次数实时从订单表读取，评分统一以技师档案的自动/人工聚合快照为准。
     */
    @Select("SELECT t.* FROM dist_service_technician t "
        + "LEFT JOIN ("
        + "SELECT technician_id, COUNT(*) AS service_count FROM ("
        + "SELECT technician_id FROM dist_rescue_order WHERE del_flag = '0' AND order_status = '3' "
        + "UNION ALL SELECT technician_id FROM dist_maintenance_order WHERE del_flag = '0' AND order_status = '3' "
        + "UNION ALL SELECT technician_id FROM dist_accessory_order WHERE del_flag = '0' AND order_status = 3 "
        + ") completed_services GROUP BY technician_id"
        + ") c ON c.technician_id = t.id "
        + "WHERE t.del_flag = '0' AND t.user_id IS NOT NULL AND t.audit_status = 'APPROVED' AND t.service_status = 'AVAILABLE' "
        + "AND (#{serviceType} = 'ACCESSORY' OR FIND_IN_SET(#{serviceType}, t.service_types)) "
        + "ORDER BY COALESCE(t.rating, 0) DESC, GREATEST(0, COALESCE(t.service_count_adjustment_offset, 0) + COALESCE(c.service_count, 0)) ASC, t.id ASC")
    List<DistServiceTechnician> selectAssignableWithLivePerformance(@Param("serviceType") String serviceType);
}
