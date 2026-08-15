package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 后台角色化业务通知列表项。 */
@Data
public class SysBusinessNoticeVO {
    private Long recipientId;
    private Long noticeId;
    private String sceneCode;
    private String eventCode;
    private String businessType;
    private String aggregateType;
    private Long aggregateId;
    private String businessNo;
    private Long storeId;
    private String priority;
    private Boolean requiresAction;
    private String redirectPath;
    private String eventVersion;
    private String noticeTitle;
    private String noticeContent;
    private String noticeType;
    private String roleKey;
    private Long deptId;
    private String deptName;
    private String readStatus;
    private String processStatus;
    private LocalDateTime readTime;
    private LocalDateTime processTime;
    private LocalDateTime createTime;
    private LocalDateTime dueTime;
    private Boolean overdue;
    private Long assignedBy;
    private LocalDateTime assignedTime;
}
