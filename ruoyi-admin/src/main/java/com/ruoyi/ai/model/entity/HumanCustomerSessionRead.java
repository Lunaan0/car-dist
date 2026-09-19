package com.ruoyi.ai.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 业务员针对人工客服会话的独立已读游标。公共队列必须按业务员隔离。 */
@Data
@TableName("agent_human_session_read")
public class HumanCustomerSessionRead {

    private String sessionId;

    private Long salesmanUserId;

    private Long lastReadMessageId;

    private LocalDateTime readTime;
}
