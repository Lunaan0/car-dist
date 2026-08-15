package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 后台业务待办可转派的候选用户。 */
@Data
public class SysBusinessNoticeAssigneeVO {
    private Long userId;
    private String userName;
    private String roleKey;
    private Long deptId;
    private String deptName;
}
