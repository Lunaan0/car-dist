package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 后台角色化业务通知列表项。 */
@Data
public class SysBusinessNoticeVO {
    private Long recipientId;
    private Long noticeId;
    private String sceneCode;
    /** 原始业务事件键，仅用于服务端解析历史通知的真实业务目标。 */
    private String eventOutId;
    private String eventCode;
    private String businessType;
    private String aggregateType;
    private Long aggregateId;
    private String businessNo;
    private Long storeId;
    private String priority;
    private Boolean requiresAction;
    private String redirectPath;
    /**
     * 当前后台客户端使用的业务导航目标。redirectPath 仅为兼容尚未升级的旧客户端保留，
     * 新客户端必须根据该字段和自身已加载的权限路由决定是否允许跳转。
     */
    private SysBusinessNoticeNavigationTargetVO navigationTarget;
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
