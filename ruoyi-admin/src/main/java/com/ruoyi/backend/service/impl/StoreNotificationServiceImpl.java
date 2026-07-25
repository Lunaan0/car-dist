package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.vo.StoreNotificationPageVO;
import com.ruoyi.backend.entity.vo.StoreNotificationVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.StoreNotificationMapper;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.backend.service.StoreNotificationService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;

/**
 * 门店端 App 通知中心服务实现。
 *
 * <p>校验当前用户为启用状态的门店角色后，委托 {@link StoreNotificationMapper} 完成分页查询与已读标记。
 * category 参数按 sceneCode 前缀映射到业务分类：
 * <ul>
 *   <li>system → scene_code LIKE 'system_%'</li>
 *   <li>finance → scene_code LIKE 'finance_%'</li>
 *   <li>work → scene_code LIKE 'work_%' OR 'after_sale_%'</li>
 *   <li>equity → scene_code LIKE 'equity_%'</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class StoreNotificationServiceImpl implements StoreNotificationService {

    private final StoreNotificationMapper mapper;
    private final IDistStoreService distStoreService;
    private final IDistUserService distUserService;

    @Override
    public StoreNotificationPageVO listNotifications(Long userId, Long storeId,
                                                     Integer pageNum, Integer pageSize,
                                                     String category, String readStatus) {
        requireActiveStoreManager(userId);
        int current = PageUtils.normalizePageNum(pageNum);
        int size = PageUtils.normalizePageSize(pageSize, 20, 100);
        String normalizedStatus = normalizeReadStatus(readStatus);
        String normalizedCategory = normalizeCategory(category);

        long total = mapper.countNotifications(userId, normalizedCategory, normalizedStatus);
        long offset = (long) (current - 1) * size;
        List<StoreNotificationVO> records = offset >= total
            ? Collections.emptyList()
            : mapper.selectNotificationPage(userId, normalizedCategory, normalizedStatus, offset, size);

        return StoreNotificationPageVO.builder()
            .total(total)
            .pages(total == 0 ? 0 : (total + size - 1) / size)
            .current(current)
            .size(size)
            .unreadCount(mapper.countUnread(userId, normalizedCategory))
            .records(records)
            .build();
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public void markRead(Long userId, Long storeId, Long notificationId) {
        requireActiveStoreManager(userId);
        if (notificationId == null || mapper.countOwnedNotification(userId, notificationId) == 0) {
            throw new ServiceException("通知存在或无权访问");
        }
        mapper.markRead(userId, notificationId);
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public void markAllRead(Long userId, Long storeId) {
        requireActiveStoreManager(userId);
        mapper.markAllRead(userId);
    }

    /* -------------------- 内部方法 -------------------- */

    /**
     * 将前端传入的 category 参数归一化为 sceneCode 前缀模式。
     * 返回 null 表示不做分类筛选。
     */
    private String normalizeCategory(String category) {
        if (category == null || category.isBlank() || "all".equals(category)) {
            return null;
        }
        return switch (category) {
            case "system", "finance", "equity" -> category;
            case "work" -> "work";
            default -> throw new ServiceException("不支持的通知分类：" + category);
        };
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

    private void requireActiveStoreManager(Long userId) {
        DistUser user = distUserService.getById(userId);
        if (user == null || user.getRoleType() != DistUserRoleType.STORE
            || Boolean.TRUE.equals(user.getStatus()) || user.getStoreId() == null) {
            throw new ServiceException("当前用户不是启用状态的门店管理员");
        }
    }
}
