package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.SalesmanNotificationPageVO;
import com.ruoyi.backend.entity.vo.SalesmanNotificationVO;
import com.ruoyi.backend.mapper.SalesmanNotificationMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;

/** 业务员 App 通知中心服务。 */
@Service
@RequiredArgsConstructor
public class SalesmanNotificationService {

    private final SalesmanNotificationMapper mapper;
    private final SalesmanStoreAccessService salesmanStoreAccessService;
    private final DistMessageNotifyService messageNotifyService;

    public SalesmanNotificationPageVO listNotifications(Long userId, Integer pageNum, Integer pageSize,
                                                         String readStatus, String sceneCode) {
        salesmanStoreAccessService.requireActiveSalesmanStore(userId);
        int current = PageUtils.normalizePageNum(pageNum);
        int size = PageUtils.normalizePageSize(pageSize, 20, 100);
        String normalizedStatus = normalizeReadStatus(readStatus);
        String normalizedSceneCode = messageNotifyService.normalizeSceneCode(sceneCode);
        long total = mapper.countNotifications(userId, normalizedStatus, normalizedSceneCode);
        long offset = (long) (current - 1) * size;
        List<SalesmanNotificationVO> records = offset >= total
            ? Collections.emptyList()
            : mapper.selectNotificationPage(userId, normalizedStatus, normalizedSceneCode, offset, size);
        return SalesmanNotificationPageVO.builder()
            .total(total)
            .pages(total == 0 ? 0 : (total + size - 1) / size)
            .current(current)
            .size(size)
            .unreadCount(mapper.countUnread(userId))
            .records(records)
            .build();
    }

    /**
     * 打开详情即视为业务员已阅览该条站内消息；读取状态只影响收件箱角标，
     * 不会改变订单、线索或提现等业务本身的处理状态。
     */
    @Transactional(rollbackFor = Exception.class)
    public SalesmanNotificationVO getNotification(Long userId, Long notificationId) {
        salesmanStoreAccessService.requireActiveSalesmanStore(userId);
        if (notificationId == null || mapper.countOwnedNotification(userId, notificationId) == 0) {
            throw new ServiceException("通知不存在或无权访问");
        }
        mapper.markRead(userId, notificationId);
        SalesmanNotificationVO notification = mapper.selectNotificationDetail(userId, notificationId);
        if (notification == null) {
            throw new ServiceException("通知不存在或当前不可见");
        }
        return notification;
    }

    public long countUnread(Long userId) {
        salesmanStoreAccessService.requireActiveSalesmanStore(userId);
        return mapper.countUnread(userId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void markRead(Long userId, Long notificationId) {
        salesmanStoreAccessService.requireActiveSalesmanStore(userId);
        if (notificationId == null || mapper.countOwnedNotification(userId, notificationId) == 0) {
            throw new ServiceException("通知不存在或无权访问");
        }
        mapper.markRead(userId, notificationId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void markAllRead(Long userId) {
        salesmanStoreAccessService.requireActiveSalesmanStore(userId);
        mapper.markAllRead(userId);
    }

    private String normalizeReadStatus(String readStatus) {
        if (readStatus == null || readStatus.isBlank() || "all".equals(readStatus)) {
            return null;
        }
        if ("unread".equals(readStatus) || "read".equals(readStatus)) {
            return readStatus;
        }
        throw new ServiceException("通知状态只支持 all、unread 或 read");
    }

}
