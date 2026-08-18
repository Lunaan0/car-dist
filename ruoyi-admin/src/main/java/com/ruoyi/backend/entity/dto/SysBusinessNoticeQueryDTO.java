package com.ruoyi.backend.entity.dto;

import lombok.Data;

import java.time.LocalDateTime;

/** 后台业务通知查询条件；权限范围由服务端根据当前登录用户计算。 */
@Data
public class SysBusinessNoticeQueryDTO {
    private String sceneCode;
    private String businessType;
    private Long deptId;
    /** 为 true 时只查询未绑定部门的通知；与 deptId 互斥，由服务层统一归一化。 */
    private Boolean unassignedDept;
    private String roleKey;
    private Long storeId;
    private String priority;
    private Boolean requiresAction;
    private String processStatus;
    private String readStatus;
    private Boolean overdue;
    private Integer pageNum;
    private Integer pageSize;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
}
