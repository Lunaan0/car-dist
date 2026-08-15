package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 后台业务待办转派请求。目标用户必须是同一通知、同部门、同岗位的已有收件人。 */
@Data
public class SysBusinessNoticeAssignDTO {
    private Long assigneeUserId;
    private String remark;
}
