package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 营销主管申请追加式审计事件。 */
@Data
@TableName("dist_marketing_manager_application_log")
public class DistMarketingManagerApplicationLog {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long applicationId;
    private String eventType;
    private String previousStatus;
    private String currentStatus;
    private Long operatorId;
    private String operatorName;
    private String reason;
    private LocalDateTime occurredAt;
    private LocalDateTime createTime;
}
