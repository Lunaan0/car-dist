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

/**
 * 车主个人通知中心。
 *
 * <p>消息日志和已读表对所有 App 身份都是同一份个人收件箱，直接复用现有查询 Mapper；
 * 本服务只移除业务员门店身份校验，不复制通知存储或已读状态。</p>
 */
@Service
@RequiredArgsConstructor
public class OwnerNotificationService {
    private final SalesmanNotificationMapper mapper;

    public SalesmanNotificationPageVO list(Long userId, Integer pageNum, Integer pageSize, String readStatus) {
        int current = PageUtils.normalizePageNum(pageNum);
        int size = PageUtils.normalizePageSize(pageSize, 20, 100);
        String status = normalizeStatus(readStatus);
        long total = mapper.countNotifications(userId, status, null);
        long offset = (long) (current - 1) * size;
        List<SalesmanNotificationVO> records = offset >= total ? Collections.emptyList()
            : mapper.selectNotificationPage(userId, status, null, offset, size);
        return SalesmanNotificationPageVO.builder()
            .total(total).pages(total == 0 ? 0 : (total + size - 1) / size)
            .current(current).size(size).unreadCount(mapper.countUnread(userId)).records(records).build();
    }

    @Transactional(rollbackFor = Exception.class)
    public SalesmanNotificationVO detail(Long userId, Long id) {
        requireOwned(userId, id);
        mapper.markRead(userId, id);
        SalesmanNotificationVO notification = mapper.selectNotificationDetail(userId, id);
        if (notification == null) {
            throw new ServiceException("通知不存在或当前不可见");
        }
        return notification;
    }

    public long countUnread(Long userId) {
        return mapper.countUnread(userId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void markRead(Long userId, Long id) {
        requireOwned(userId, id);
        mapper.markRead(userId, id);
    }

    @Transactional(rollbackFor = Exception.class)
    public void markAllRead(Long userId) {
        mapper.markAllRead(userId);
    }

    private void requireOwned(Long userId, Long id) {
        if (id == null || mapper.countOwnedNotification(userId, id) == 0) {
            throw new ServiceException("通知不存在或无权访问");
        }
    }

    private String normalizeStatus(String value) {
        if (value == null || value.isBlank() || "all".equals(value)) return null;
        if ("read".equals(value) || "unread".equals(value)) return value;
        throw new ServiceException("通知状态只支持 all、unread 或 read");
    }
}
