package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 代理单次门店工作计划；业务内容与组织信息均按提交时事实留存快照。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_agent_work_plan")
public class AgentWorkPlan extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String planNo;
    private String requestId;
    private Long agentUserId;
    private String agentName;
    private Long agentCompanyId;
    private String agentCompanyName;
    private String agentLevel;
    private Long storeId;
    private String storeName;
    private String storeAddress;
    private String workType;
    private String title;
    private String workContent;
    private LocalDateTime plannedStartTime;
    private LocalDateTime plannedEndTime;
    private String status;
    private Integer reviewRound;
    private Long reviewerUserId;
    private String reviewerName;
    private LocalDateTime reviewedTime;
    private String reviewOpinion;
    private String rejectReason;
    private LocalDateTime actualStartTime;
    private LocalDateTime actualEndTime;
    private String completionSummary;
    private String discoveredIssues;
    private String followUpActions;
    private String photoObjectKeys;
    private String cancelReason;
    private Long cancelledByUserId;
    private String cancelledByName;
    private LocalDateTime cancelledTime;
    private Integer version;
}
