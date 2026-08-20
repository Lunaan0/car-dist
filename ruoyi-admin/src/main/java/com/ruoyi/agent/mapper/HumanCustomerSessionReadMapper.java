package com.ruoyi.agent.mapper;

import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

/** 人工客服已读游标 Mapper，使用 SQL upsert 保证并发下游标只增不减。 */
public interface HumanCustomerSessionReadMapper {

    Long countUnreadOwnerMessagesForSalesman(@Param("salesmanUserId") Long salesmanUserId,
                                             @Param("timeoutAt") LocalDateTime timeoutAt);

    Long countPendingCustomersForSalesman(@Param("salesmanUserId") Long salesmanUserId,
                                          @Param("timeoutAt") LocalDateTime timeoutAt);

    Long selectLastReadMessageId(@Param("sessionId") String sessionId,
                                 @Param("salesmanUserId") Long salesmanUserId);

    int upsertReadCursor(@Param("sessionId") String sessionId,
                         @Param("salesmanUserId") Long salesmanUserId,
                         @Param("lastReadMessageId") Long lastReadMessageId);
}
