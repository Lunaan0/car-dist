package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.backend.entity.domain.AgentWorkPlan;
import com.ruoyi.backend.entity.vo.AgentWorkPlanSummaryVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface AgentWorkPlanMapper extends BaseMapper<AgentWorkPlan> {
    @Select("SELECT * FROM dist_agent_work_plan WHERE id=#{id} FOR UPDATE")
    AgentWorkPlan selectByIdForUpdate(@Param("id") Long id);

    @Select("SELECT " +
        "COALESCE(SUM(CASE WHEN planned_start_time>=#{dayStart} AND planned_start_time<#{dayEnd} THEN 1 ELSE 0 END),0) AS today, " +
        "COALESCE(SUM(CASE WHEN status='pending_review' THEN 1 ELSE 0 END),0) AS pendingReview, " +
        "COALESCE(SUM(CASE WHEN status='approved' THEN 1 ELSE 0 END),0) AS pendingExecution, " +
        "COALESCE(SUM(CASE WHEN status='in_progress' THEN 1 ELSE 0 END),0) AS inProgress, " +
        "COALESCE(SUM(CASE WHEN status='completed' THEN 1 ELSE 0 END),0) AS completed, " +
        "COALESCE(SUM(CASE WHEN status IN ('approved','in_progress') AND planned_end_time<#{now} THEN 1 ELSE 0 END),0) AS overdue " +
        "FROM dist_agent_work_plan WHERE agent_user_id=#{agentUserId}")
    AgentWorkPlanSummaryVO selectAppSummary(@Param("agentUserId") Long agentUserId,
                                            @Param("dayStart") LocalDateTime dayStart,
                                            @Param("dayEnd") LocalDateTime dayEnd,
                                            @Param("now") LocalDateTime now);

    @Update("UPDATE dist_agent_work_plan SET status=#{afterStatus}, version=version+1, update_time=NOW(), " +
        "reviewer_user_id=#{reviewerId}, reviewer_name=#{reviewerName}, reviewed_time=#{reviewedTime}, " +
        "review_opinion=#{opinion}, reject_reason=#{rejectReason} " +
        "WHERE id=#{id} AND status=#{beforeStatus} AND version=#{version}")
    int review(@Param("id") Long id, @Param("beforeStatus") String beforeStatus,
               @Param("afterStatus") String afterStatus, @Param("version") Integer version,
               @Param("reviewerId") Long reviewerId, @Param("reviewerName") String reviewerName,
               @Param("reviewedTime") LocalDateTime reviewedTime, @Param("opinion") String opinion,
               @Param("rejectReason") String rejectReason);

    @Update("UPDATE dist_agent_work_plan SET status=#{afterStatus}, version=version+1, update_time=NOW(), " +
        "actual_start_time=CASE WHEN #{afterStatus}='in_progress' THEN #{now} ELSE actual_start_time END, " +
        "cancel_reason=CASE WHEN #{afterStatus}='cancelled' THEN #{remark} ELSE cancel_reason END, " +
        "cancelled_by_user_id=CASE WHEN #{afterStatus}='cancelled' THEN #{operatorId} ELSE cancelled_by_user_id END, " +
        "cancelled_by_name=CASE WHEN #{afterStatus}='cancelled' THEN #{operatorName} ELSE cancelled_by_name END, " +
        "cancelled_time=CASE WHEN #{afterStatus}='cancelled' THEN #{now} ELSE cancelled_time END " +
        "WHERE id=#{id} AND status=#{beforeStatus} AND version=#{version}")
    int transition(@Param("id") Long id, @Param("beforeStatus") String beforeStatus,
                   @Param("afterStatus") String afterStatus, @Param("version") Integer version,
                   @Param("now") LocalDateTime now, @Param("remark") String remark,
                   @Param("operatorId") Long operatorId, @Param("operatorName") String operatorName);
}
