package com.ruoyi.backend.entity.vo;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/** 业务通知筛选项；仅返回系统原始字段，中文展示规则由前端维护。 */
@Data
@Builder
public class SysBusinessNoticeFilterOptionsVO {
    private List<SysBusinessNoticeRoleOptionVO> roles;
    private List<SysBusinessNoticeDeptOptionVO> departments;
}
