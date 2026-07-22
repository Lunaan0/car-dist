package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.SalesmanNotificationPageVO;
import com.ruoyi.backend.entity.vo.SalesmanNotificationVO;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.enums.DistUserRoleType;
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
    private final IDistUserService distUserService;

    public SalesmanNotificationPageVO listNotifications(Long userId, Integer pageNum, Integer pageSize,
                                                         String readStatus) {
        requireActiveSalesman(userId);
        int current = PageUtils.normalizePageNum(pageNum);
        int size = PageUtils.normalizePageSize(pageSize, 20, 100);
        String normalizedStatus = normalizeReadStatus(readStatus);
        long total = mapper.countNotifications(userId, normalizedStatus);
        long offset = (long) (current - 1) * size;
        List<SalesmanNotificationVO> records = offset >= total
            ? Collections.emptyList() : mapper.selectNotificationPage(userId, normalizedStatus, offset, size);
        return SalesmanNotificationPageVO.builder()
            .total(total)
            .pages(total == 0 ? 0 : (total + size - 1) / size)
            .current(current)
            .size(size)
            .unreadCount(mapper.countUnread(userId))
            .records(records)
            .build();
    }

    @Transactional(rollbackFor = Exception.class)
    public void markRead(Long userId, Long notificationId) {
        requireActiveSalesman(userId);
        if (notificationId == null || mapper.countOwnedNotification(userId, notificationId) == 0) {
            throw new ServiceException("通知不存在或无权访问");
        }
        mapper.markRead(userId, notificationId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void markAllRead(Long userId) {
        requireActiveSalesman(userId);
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

    private void requireActiveSalesman(Long userId) {
        DistUser user = distUserService.getById(userId);
        if (user == null || user.getRoleType() != DistUserRoleType.SALESMAN || Boolean.TRUE.equals(user.getStatus())) {
            throw new ServiceException("当前用户不是启用状态的业务员");
        }
    }
}
