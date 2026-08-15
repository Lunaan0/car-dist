package com.ruoyi.backend.mapper;

import com.ruoyi.backend.entity.vo.SalesmanNotificationVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SalesmanNotificationMapper {

    long countNotifications(@Param("userId") Long userId,
                            @Param("readStatus") String readStatus,
                            @Param("sceneCode") String sceneCode);

    List<SalesmanNotificationVO> selectNotificationPage(@Param("userId") Long userId,
                                                        @Param("readStatus") String readStatus,
                                                        @Param("sceneCode") String sceneCode,
                                                        @Param("offset") long offset,
                                                         @Param("pageSize") int pageSize);

    SalesmanNotificationVO selectNotificationDetail(@Param("userId") Long userId,
                                                     @Param("notificationId") Long notificationId);

    long countUnread(@Param("userId") Long userId);

    long countOwnedNotification(@Param("userId") Long userId, @Param("notificationId") Long notificationId);

    int markRead(@Param("userId") Long userId, @Param("notificationId") Long notificationId);

    int markAllRead(@Param("userId") Long userId);
}
