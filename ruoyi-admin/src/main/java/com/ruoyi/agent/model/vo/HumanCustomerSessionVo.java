package com.ruoyi.agent.model.vo;

import java.time.LocalDateTime;
import java.util.Date;

/** 人工客服会话原始数据。 */
public record HumanCustomerSessionVo(
    String id,
    String aiConversationId,
    Long ownerUserId,
    String ownerName,
    String ownerPhone,
    Long salesmanUserId,
    String salesmanName,
    Long storeId,
    String status,
    String latestContent,
    Long unreadCount,
    LocalDateTime lastMessageAt,
    LocalDateTime assignedAt,
    LocalDateTime closedAt,
    Date createTime,
    boolean overtimeOpen
) {
    /** 兼容现有扩展模块和测试构造方式；未提供时按未超时开放处理。 */
    public HumanCustomerSessionVo(String id, String aiConversationId, Long ownerUserId, String ownerName,
                                  String ownerPhone, Long salesmanUserId, String salesmanName, Long storeId,
                                  String status, String latestContent, Long unreadCount,
                                  LocalDateTime lastMessageAt, LocalDateTime assignedAt, LocalDateTime closedAt,
                                  Date createTime) {
        this(id, aiConversationId, ownerUserId, ownerName, ownerPhone, salesmanUserId, salesmanName, storeId,
            status, latestContent, unreadCount, lastMessageAt, assignedAt, closedAt, createTime, false);
    }
}
