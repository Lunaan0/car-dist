package com.ruoyi.backend.mapper;

import com.ruoyi.backend.entity.vo.StoreNotificationVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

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
                            @Param("readStatus") String readStatus,
                            @Param("sceneCode") String sceneCode);

    List<StoreNotificationVO> selectNotificationPage(@Param("userId") Long userId,
                                                     @Param("category") String category,
                                                     @Param("readStatus") String readStatus,
                                                     @Param("sceneCode") String sceneCode,
                                                     @Param("offset") long offset,
                                                      @Param("pageSize") int pageSize);

    StoreNotificationVO selectNotificationDetail(@Param("userId") Long userId,
                                                  @Param("notificationId") Long notificationId,
                                                  @Param("category") String category,
                                                  @Param("readStatus") String readStatus,
                                                  @Param("sceneCode") String sceneCode);

    long countUnread(@Param("userId") Long userId,
                     @Param("category") String category,
                      @Param("sceneCode") String sceneCode);

    List<Map<String, Object>> selectCategoryStatistics(@Param("userId") Long userId);

    long countOwnedNotification(@Param("userId") Long userId, @Param("notificationId") Long notificationId);

    int markRead(@Param("userId") Long userId, @Param("notificationId") Long notificationId);

    /** 将当前店长可见的指定分类通知批量标记为已读。 */
    int markCategoryRead(@Param("userId") Long userId, @Param("category") String category,
                         @Param("sceneCode") String sceneCode);

    int markAllRead(@Param("userId") Long userId);
}
