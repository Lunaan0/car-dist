package com.ruoyi.backend.mapper;

import com.ruoyi.backend.entity.vo.StoreNotificationVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 门店端通知查询 Mapper。
 *
 * <p>复用 dist_message_notify_log 表和 dist_app_notification_read 已读记录表，
 * 按门店店长维度分页查询通知并支持分类与已读状态筛选。</p>
 */
@Mapper
public interface StoreNotificationMapper {

    long countNotifications(@Param("userId") Long userId,
                            @Param("category") String category,
                            @Param("readStatus") String readStatus);

    List<StoreNotificationVO> selectNotificationPage(@Param("userId") Long userId,
                                                     @Param("category") String category,
                                                     @Param("readStatus") String readStatus,
                                                     @Param("offset") long offset,
                                                     @Param("pageSize") int pageSize);

    long countUnread(@Param("userId") Long userId,
                     @Param("category") String category);

    long countOwnedNotification(@Param("userId") Long userId, @Param("notificationId") Long notificationId);

    int markRead(@Param("userId") Long userId, @Param("notificationId") Long notificationId);

    int markAllRead(@Param("userId") Long userId);
}
