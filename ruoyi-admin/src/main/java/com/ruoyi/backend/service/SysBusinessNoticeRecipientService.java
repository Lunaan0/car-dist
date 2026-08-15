package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.SysBusinessNoticeQueryDTO;
import com.ruoyi.backend.entity.vo.SysBusinessNoticePageVO;
import com.ruoyi.backend.entity.vo.SysBusinessNoticeAssigneeVO;
import com.ruoyi.backend.entity.vo.SysBusinessNoticeVO;
import com.ruoyi.backend.mapper.SysBusinessNoticeRecipientMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** 后台业务通知的角色化收件、已读和处理状态服务。 */
@Service
@RequiredArgsConstructor
public class SysBusinessNoticeRecipientService {
    private final SysBusinessNoticeRecipientMapper mapper;

    public int createRecipients(Long noticeId, List<String> roleKeys, boolean includeAdmin, LocalDateTime dueTime) {
        return createRecipients(noticeId, roleKeys, includeAdmin, dueTime, null, null, "pending");
    }

    public int createRecipients(Long noticeId, List<String> roleKeys, boolean includeAdmin, LocalDateTime dueTime,
                                 Map<String, String> roleTitles, Map<String, String> roleContents) {
        return createRecipients(noticeId, roleKeys, includeAdmin, dueTime, roleTitles, roleContents, "pending");
    }

    /**
     * Creates one inbox row per authorized recipient. Informational scenes start as completed so they remain
     * visible in history without inflating the backend workbench pending count.
     */
    public int createRecipients(Long noticeId, List<String> roleKeys, boolean includeAdmin, LocalDateTime dueTime,
                                 Map<String, String> roleTitles, Map<String, String> roleContents,
                                 String initialProcessStatus) {
        if (noticeId == null || (!includeAdmin && (roleKeys == null || roleKeys.isEmpty()))) {
            return 0;
        }
        return mapper.insertRecipients(noticeId, roleKeys, includeAdmin, dueTime, roleTitles, roleContents,
            normalizeProcessStatus(initialProcessStatus));
    }

    public SysBusinessNoticePageVO page(Long userId, SysBusinessNoticeQueryDTO query) {
        if (userId == null) {
            throw new ServiceException("后台登录用户不存在");
        }
        SysBusinessNoticeQueryDTO source = query == null ? new SysBusinessNoticeQueryDTO() : query;
        int current = PageUtils.normalizePageNum(source.getPageNum());
        int size = PageUtils.normalizePageSize(source.getPageSize(), 20, 100);
        String readStatus = normalize(source.getReadStatus(), "readStatus", "all", "read", "unread");
        String processStatus = normalize(source.getProcessStatus(), "processStatus", "", "pending", "processing", "completed", "closed", "expired");
        long total = mapper.countVisible(userId, trim(source.getSceneCode()), trim(source.getBusinessType()),
            source.getDeptId(), trim(source.getRoleKey()), source.getStoreId(), trim(source.getPriority()),
            source.getRequiresAction(), readStatus, emptyToNull(processStatus),
            source.getOverdue(), source.getStartTime(), source.getEndTime());
        long offset = (long) (current - 1) * size;
        List<com.ruoyi.backend.entity.vo.SysBusinessNoticeVO> records = offset >= total
            ? Collections.emptyList()
            : mapper.selectPage(userId, trim(source.getSceneCode()), trim(source.getBusinessType()), source.getDeptId(),
                trim(source.getRoleKey()), source.getStoreId(), trim(source.getPriority()), source.getRequiresAction(),
                readStatus, emptyToNull(processStatus),
                source.getOverdue(), source.getStartTime(), source.getEndTime(), offset, size);
        return SysBusinessNoticePageVO.builder()
            .total(total).pages(total == 0 ? 0 : (total + size - 1) / size)
            .current(current).size(size).unreadCount(mapper.countUnread(userId))
            .pendingCount(mapper.countPending(userId)).overdueCount(mapper.countOverdue(userId))
            .records(records).build();
    }

    public java.util.Map<String, Long> countSummary(Long userId) {
        if (userId == null) {
            throw new ServiceException("后台登录用户不存在");
        }
        return java.util.Map.of("unreadCount", mapper.countUnread(userId),
            "pendingCount", mapper.countPending(userId),
            "overdueCount", mapper.countOverdue(userId));
    }

    /**
     * 后台消息详情以收件人记录作为访问边界。打开详情只记录已读，
     * 不能因为查看消息而推进或完成实际业务待办。
     */
    @Transactional(rollbackFor = Exception.class)
    public com.ruoyi.backend.entity.vo.SysBusinessNoticeVO detail(Long userId, Long recipientId) {
        requireOwned(userId, recipientId);
        mapper.markRead(userId, recipientId);
        com.ruoyi.backend.entity.vo.SysBusinessNoticeVO notice = mapper.selectDetail(userId, recipientId);
        if (notice == null) {
            throw new ServiceException("业务通知不存在或当前不可见");
        }
        return notice;
    }

    @Transactional(rollbackFor = Exception.class)
    public void markRead(Long userId, Long recipientId) {
        requireOwned(userId, recipientId);
        mapper.markRead(userId, recipientId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void markAllRead(Long userId) {
        mapper.markAllRead(userId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void process(Long userId, Long recipientId, String status, String remark) {
        requireOwned(userId, recipientId);
        // Reading a notice and completing its business task are separate actions. Allow the
        // operator to start, finish, or explicitly close a task; SQL enforces transitions.
        String normalized = normalize(status, "processStatus", "processing", "completed", "closed", "expired");
        if (mapper.process(userId, recipientId, normalized, trim(remark)) != 1) {
            throw new ServiceException("业务通知处理状态更新失败");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void processByBusinessEvent(Long userId, String sceneCode, String outId, String status, String remark) {
        if (userId == null || trim(sceneCode) == null || trim(outId) == null) {
            return;
        }
        String normalized = normalize(status, "processStatus", "processing", "completed", "closed", "expired");
        mapper.processByBusinessEvent(userId, trim(sceneCode), trim(outId), normalized, trim(remark));
    }

    @Transactional(rollbackFor = Exception.class)
    public void processByBusinessEventPrefix(Long userId, String sceneCode, String outIdPrefix, String status,
                                             String remark) {
        if (userId == null || trim(sceneCode) == null || trim(outIdPrefix) == null) {
            return;
        }
        String normalized = normalize(status, "processStatus", "processing", "completed", "closed", "expired");
        mapper.processByBusinessEventPrefix(userId, trim(sceneCode), trim(outIdPrefix), normalized, trim(remark));
    }

    /**
     * Escalation is intentionally a one-time unread reminder for department managers. It does not create another
     * business event, so the original workflow completion still closes the same recipient record.
     */
    @Transactional(rollbackFor = Exception.class)
    public int escalateOverdueManagerRecipients() {
        int managerReminders = mapper.escalateOverdueManagerRecipients();
        // admin 不能预先接收普通业务待办；只有职责部门逾期后才创建独立升级收件行。
        // 唯一键保证多实例定时任务并发执行时，同一通知对同一 admin 只生成一条升级记录。
        int adminEscalations = mapper.insertOverdueAdminEscalationRecipients();
        return managerReminders + adminEscalations;
    }

    public List<SysBusinessNoticeAssigneeVO> listAssignees(Long userId, Long recipientId) {
        requireAssignmentSource(userId, recipientId);
        return mapper.selectAssignees(userId, recipientId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void assign(Long userId, Long recipientId, Long assigneeUserId, String remark) {
        SysBusinessNoticeVO source = requireAssignmentSource(userId, recipientId);
        if (assigneeUserId == null || assigneeUserId.equals(userId)) {
            throw new ServiceException("转派目标必须是其他有效用户");
        }
        if (!"pending".equals(source.getProcessStatus()) && !"processing".equals(source.getProcessStatus())) {
            throw new ServiceException("已完成或已关闭的待办不能转派");
        }
        String normalizedRemark = trim(remark);
        if (normalizedRemark != null && normalizedRemark.length() > 1000) {
            normalizedRemark = normalizedRemark.substring(0, 1000);
        }
        if (mapper.countAssignee(source.getNoticeId(), source.getDeptId(), source.getRoleKey(), assigneeUserId) != 1) {
            throw new ServiceException("转派目标不在当前待办的授权范围内");
        }
        String assignmentRemark = normalizedRemark == null || normalizedRemark.isEmpty() ? "已转派" : "已转派：" + normalizedRemark;
        mapper.closeAssignableRecipients(source.getNoticeId(), source.getDeptId(), source.getRoleKey(), assigneeUserId,
            assignmentRemark);
        if (mapper.activateAssignee(source.getNoticeId(), source.getDeptId(), source.getRoleKey(), assigneeUserId,
            userId, normalizedRemark) != 1) {
            throw new ServiceException("转派目标状态更新失败");
        }
        if (mapper.insertAssignmentLog(source.getNoticeId(), userId, assigneeUserId, userId, normalizedRemark) != 1) {
            throw new ServiceException("转派记录保存失败");
        }
    }

    private SysBusinessNoticeVO requireAssignmentSource(Long userId, Long recipientId) {
        if (userId == null || recipientId == null) {
            throw new ServiceException("业务待办参数不完整");
        }
        SysBusinessNoticeVO source = mapper.selectAssignmentSource(userId, recipientId);
        if (source == null) {
            throw new ServiceException("仅部门主管可以转派本人负责的待办");
        }
        return source;
    }

    private void requireOwned(Long userId, Long recipientId) {
        if (userId == null || recipientId == null || mapper.countOwned(userId, recipientId) == 0) {
            throw new ServiceException("业务通知不存在或无权访问");
        }
    }

    private String normalize(String value, String field, String... supported) {
        String normalized = trim(value);
        if (normalized == null || normalized.isEmpty()) {
            return supported.length > 0 && "all".equals(supported[0]) ? null : "";
        }
        for (String item : supported) {
            if (item.equals(normalized)) {
                return "all".equals(normalized) ? null : normalized;
            }
        }
        throw new ServiceException(field + " 参数不合法");
    }

    private String emptyToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }

    private String trim(String value) {
        return value == null ? null : value.trim();
    }

    private String normalizeProcessStatus(String value) {
        String normalized = trim(value);
        return "completed".equals(normalized) ? normalized : "pending";
    }
}
