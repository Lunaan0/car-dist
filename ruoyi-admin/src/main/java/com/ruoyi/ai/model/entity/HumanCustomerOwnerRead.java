package com.ruoyi.ai.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 车主针对人工客服会话的已读游标。每个会话只允许其所属车主维护自己的读取位置。 */
@Data
@TableName("agent_human_session_owner_read")
public class HumanCustomerOwnerRead {

    private String sessionId;

    private Long ownerUserId;

    private Long lastReadMessageId;

    private LocalDateTime readTime;
}
