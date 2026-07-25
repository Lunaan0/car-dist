package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.StoreNotificationPageVO;

/**
 * 门店端 App 通知中心服务。
 *
 * <p>面向店长角色，分页查询其接收到的消息通知，支持按业务分类和已读状态筛选，
 * 并提供单条 / 全部标记已读能力。</p>
 */
public interface StoreNotificationService {

    /**
     * 分页查询门店通知。
     *
     * @param userId     当前店长用户ID
     * @param storeId    当前门店ID（预留，暂以 userId 作为 receiverUserId 筛选）
     * @param pageNum    页码，从 1 开始
     * @param pageSize   每页条数
     * @param category   分类筛选：system/finance/work/equity，为空或 all 表示不筛选
     * @param readStatus 已读状态筛选：all/unread/read，为空视为 all
     */
    StoreNotificationPageVO listNotifications(Long userId, Long storeId,
                                              Integer pageNum, Integer pageSize,
                                              String category, String readStatus);

    /**
     * 标记单条通知为已读。
     *
     * @param userId         当前店长用户ID
     * @param storeId        当前门店ID（预留）
     * @param notificationId 通知ID
     */
    void markRead(Long userId, Long storeId, Long notificationId);

    /**
     * 标记当前店长全部通知为已读。
     *
     * @param userId  当前店长用户ID
     * @param storeId 当前门店ID（预留）
     */
    void markAllRead(Long userId, Long storeId);
}
