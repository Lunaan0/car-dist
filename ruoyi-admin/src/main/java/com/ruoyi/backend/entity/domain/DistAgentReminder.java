package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 代理对直属下级发出的业务督办记录。 */
@Data
@EqualsAndHashCode(callSuper = false)
@TableName("dist_agent_reminder")
public class DistAgentReminder extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long senderUserId;
    private Long targetUserId;
    private Long targetCompanyId;
    private String reminderType;
    private String reminderContent;
    private String reminderStatus;
}
