package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 工作计划不可变操作日志。 */
@Data
@TableName("dist_agent_work_plan_log")
public class AgentWorkPlanLog {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long planId;
    private String action;
    private String operatorType;
    private Long operatorId;
    private String operatorName;
    private String beforeStatus;
    private String afterStatus;
    private Integer reviewRound;
    private String remark;
    private LocalDateTime createTime;
}
