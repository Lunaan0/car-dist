package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 后台业务通知的具体收件人及处理状态。普通 sys_notice 公告不使用此表。 */
@Data
@TableName("sys_notice_business_recipient")
public class SysBusinessNoticeRecipient {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long noticeId;
    private Long userId;
    private Long deptId;
    private String roleKey;
    private String noticeTitle;
    private String noticeContent;
    private LocalDateTime dueTime;
    private LocalDateTime readTime;
    private String processStatus;
    private LocalDateTime processTime;
    private Long processBy;
    private String processRemark;
    private LocalDateTime escalatedTime;
    private Integer escalationCount;
    private LocalDateTime createTime;
}
