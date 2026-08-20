package com.ruoyi.agent.mapper;

import org.apache.ibatis.annotations.Param;

/** 车主人工客服已读游标 Mapper，聚合统计和单调递增写入均由数据库原子完成。 */
public interface HumanCustomerOwnerReadMapper {

    Long countUnreadSalesmanMessagesForOwner(@Param("ownerUserId") Long ownerUserId);

    int upsertReadCursor(@Param("sessionId") String sessionId,
                         @Param("ownerUserId") Long ownerUserId,
                         @Param("lastReadMessageId") Long lastReadMessageId);
}
