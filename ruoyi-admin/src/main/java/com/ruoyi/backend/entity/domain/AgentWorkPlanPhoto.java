package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 记录计划执行期间已上传的私有照片，用于服务端配额和孤立对象清理。 */
@Data
@TableName("dist_agent_work_plan_photo")
public class AgentWorkPlanPhoto {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long planId;
    private Long agentUserId;
    private String objectKey;
    private LocalDateTime createTime;
}
