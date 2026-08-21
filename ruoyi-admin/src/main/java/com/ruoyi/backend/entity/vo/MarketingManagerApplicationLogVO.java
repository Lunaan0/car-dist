package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 管理端展示用营销主管申请审计事件。 */
@Data
public class MarketingManagerApplicationLogVO {
    private Long id;
    private String eventType;
    private String previousStatus;
    private String currentStatus;
    private Long operatorId;
    private String operatorName;
    private String reason;
    private LocalDateTime occurredAt;
}
