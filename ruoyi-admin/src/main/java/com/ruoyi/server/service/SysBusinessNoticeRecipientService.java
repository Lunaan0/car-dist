package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.server.entity.dto.SysBusinessNoticeQueryDTO;
import com.ruoyi.server.entity.vo.SysBusinessNoticePageVO;
import com.ruoyi.server.entity.vo.SysBusinessNoticeFilterOptionsVO;
import com.ruoyi.server.entity.vo.SysBusinessNoticeAssigneeVO;
import com.ruoyi.server.entity.vo.SysBusinessNoticeNavigationTargetVO;
import com.ruoyi.server.entity.vo.SysBusinessNoticeVO;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.vo.SalesLeadOrderVO;
import com.ruoyi.server.mapper.DistAfterSaleCaseMapper;
import com.ruoyi.server.mapper.DistFinanceWithdrawalMapper;
import com.ruoyi.server.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.mapper.DistRescueOrderMapper;
import com.ruoyi.server.mapper.DistSalesLeadOrderMapper;
import com.ruoyi.server.mapper.SysBusinessNoticeRecipientMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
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

    /**
     * 这些业务查询依赖均用于验证通知关联实体是否仍存在。保留可选注入可使只部署基础通知迁移表的旧环境
     * 继续展示通知详情，只是不为无法验证的目标生成跳转入口。
     */
    @Autowired(required = false)
    private DistOrderMapper orderMapper;

    @Autowired(required = false)
    private DistSalesLeadOrderMapper salesLeadOrderMapper;

    @Autowired(required = false)
    private DistFinanceWithdrawalMapper withdrawalMapper;

    @Autowired(required = false)
    private DistAfterSaleCaseMapper afterSaleCaseMapper;

    @Autowired(required = false)
    private DistMaintenanceOrderMapper maintenanceOrderMapper;

    @Autowired(required = false)
    private DistRescueOrderMapper rescueOrderMapper;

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
        boolean unassignedDept = Boolean.TRUE.equals(source.getUnassignedDept());
        // “未归属部门”与具体部门不能同时生效。标志位为 true 时忽略 deptId，避免产生永远不可能命中的条件。
        Long deptId = unassignedDept ? null : source.getDeptId();
        long total = mapper.countVisible(userId, trim(source.getSceneCode()), trim(source.getBusinessType()),
            deptId, unassignedDept, trim(source.getRoleKey()), source.getStoreId(), trim(source.getPriority()),
            source.getRequiresAction(), readStatus, emptyToNull(processStatus),
            source.getOverdue(), source.getStartTime(), source.getEndTime());
        long offset = (long) (current - 1) * size;
        List<com.ruoyi.server.entity.vo.SysBusinessNoticeVO> records = offset >= total
            ? Collections.emptyList()
            : mapper.selectPage(userId, trim(source.getSceneCode()), trim(source.getBusinessType()), deptId,
                unassignedDept, trim(source.getRoleKey()), source.getStoreId(), trim(source.getPriority()), source.getRequiresAction(),
                readStatus, emptyToNull(processStatus),
                source.getOverdue(), source.getStartTime(), source.getEndTime(), offset, size);
        return SysBusinessNoticePageVO.builder()
            .total(total).pages(total == 0 ? 0 : (total + size - 1) / size)
            .current(current).size(size).unreadCount(mapper.countUnread(userId))
            .pendingCount(mapper.countPending(userId)).overdueCount(mapper.countOverdue(userId))
            .records(records).build();
    }

    public SysBusinessNoticeFilterOptionsVO filterOptions() {
        return SysBusinessNoticeFilterOptionsVO.builder()
            .roles(mapper.selectEnabledRoleOptions())
            .departments(mapper.selectEnabledDeptOptions())
            .build();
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
    public com.ruoyi.server.entity.vo.SysBusinessNoticeVO detail(Long userId, Long recipientId) {
        requireOwned(userId, recipientId);
        mapper.markRead(userId, recipientId);
        com.ruoyi.server.entity.vo.SysBusinessNoticeVO notice = mapper.selectDetail(userId, recipientId);
        if (notice == null) {
            throw new ServiceException("业务通知不存在或当前不可见");
        }
        // 目标在读取时计算而非写死到事件表。这样历史记录即使保存了已失效的菜单路径，
        // 新版后台也只会给出当前可验证的业务实体，不会把用户带到 404。
        notice.setNavigationTarget(resolveNavigationTarget(notice));
        return notice;
    }

    private SysBusinessNoticeNavigationTargetVO resolveNavigationTarget(SysBusinessNoticeVO notice) {
        String sceneCode = trim(notice.getSceneCode());
        if (sceneCode == null) {
            return null;
        }
        if ("exception".equals(sceneCode)) {
            return target("business_outbox", null, null, null);
        }
        if ("lead".equals(sceneCode)) {
            return resolveLeadOrderTarget(notice);
        }
        if ("withdrawal".equals(sceneCode) && exists(withdrawalMapper, notice.getAggregateId())) {
            return target("finance_withdrawal", notice.getAggregateId(), null, null);
        }
        if ("store_agent_upgrade_submitted".equals(sceneCode) && validId(notice.getAggregateId())) {
            return target("store_agent_upgrade", notice.getAggregateId(), null, null);
        }
        if ("after_sale".equals(sceneCode)) {
            if ("maintenance_order".equals(notice.getAggregateType())
                && exists(maintenanceOrderMapper, notice.getAggregateId())) {
                return target("service_order", notice.getAggregateId(), "maintenance", null);
            }
            if ("rescue_order".equals(notice.getAggregateType())
                && exists(rescueOrderMapper, notice.getAggregateId())) {
                return target("service_order", notice.getAggregateId(), "rescue", null);
            }
            if ("after_sale_case".equals(notice.getAggregateType())
                && exists(afterSaleCaseMapper, notice.getAggregateId())) {
                return target("after_sale_case", notice.getAggregateId(), null, null);
            }
            return null;
        }
        if ("order_department_task".equals(sceneCode)) {
            return resolveOrderDepartmentTaskTarget(notice);
        }
        if ("order".equals(sceneCode) && findOrder(notice.getAggregateId()) != null) {
            return target("car_order", notice.getAggregateId(), null, null);
        }
        return null;
    }

    /**
     * 部门待办的收件人没有统一订单页权限，因此不能把所有任务都指向订单详情。
     * 事件键中的部门和任务类型是服务端生成的稳定业务事实，按它们选择岗位实际办理的页面。
     */
    private SysBusinessNoticeNavigationTargetVO resolveOrderDepartmentTaskTarget(SysBusinessNoticeVO notice) {
        Long orderId = firstPositiveNumber(notice.getEventOutId());
        if (!validId(orderId)) {
            return null;
        }
        CarOrder order = findOrder(orderId);
        if (order == null) {
            return null;
        }
        String orderNo = resolveOrderNo(order, notice.getBusinessNo());
        String eventOutId = trim(notice.getEventOutId());
        if (eventOutId == null) {
            return null;
        }
        if (eventOutId.contains(":finance:") || eventOutId.contains(":finance_payment:")) {
            return orderNo == null ? null : target("finance_case", null, null, orderNo);
        }
        if (eventOutId.contains(":insurance:")) {
            return orderNo == null ? null : target("insurance_order", null, null, orderNo);
        }
        if (eventOutId.contains(":license:")) {
            return orderNo == null ? null : target("license_order", null, null, orderNo);
        }
        return target("car_order", order.getId(), null, null);
    }

    /**
     * 线索逾期事件的第一个数字是跟进计划 ID，最后一个数字才是线索 ID；优先使用
     * businessNo 中的 LEAD-编号，避免历史事件格式变化时把计划误判为线索。
     */
    private SysBusinessNoticeNavigationTargetVO resolveLeadOrderTarget(SysBusinessNoticeVO notice) {
        if (salesLeadOrderMapper == null) {
            return null;
        }
        Long leadId = parseLeadId(notice.getBusinessNo());
        if (!validId(leadId)) {
            leadId = lastPositiveNumber(notice.getEventOutId());
        }
        if (!validId(leadId)) {
            return null;
        }
        List<SalesLeadOrderVO> orders = salesLeadOrderMapper.selectOrders(leadId);
        if (orders == null || orders.isEmpty() || !validId(orders.get(0).getOrderId())) {
            return null;
        }
        CarOrder order = findOrder(orders.get(0).getOrderId());
        return order == null ? null : target("car_order", order.getId(), null, null);
    }

    private SysBusinessNoticeNavigationTargetVO target(String type, Long id, String subtype, String businessNo) {
        SysBusinessNoticeNavigationTargetVO target = new SysBusinessNoticeNavigationTargetVO();
        target.setType(type);
        target.setId(id);
        target.setSubtype(subtype);
        target.setBusinessNo(businessNo);
        return target;
    }

    private String resolveOrderNo(CarOrder order, String fallback) {
        String orderNo = order == null ? null : trim(order.getOrderNo());
        if (orderNo != null) {
            return orderNo;
        }
        String normalizedFallback = trim(fallback);
        if (normalizedFallback != null && !normalizedFallback.matches("\\d+")) {
            return normalizedFallback;
        }
        return null;
    }

    /**
     * 通知中心只负责判断实体是否仍存在，不在这里绕过业务页面的数据范围校验。
     * 目标页面在加载详情或列表时仍按当前账号的权限和数据范围执行最终校验。
     */
    private boolean exists(BaseMapper<?> mapper, Long id) {
        return validId(id) && mapper != null && mapper.selectById(id) != null;
    }

    private CarOrder findOrder(Long orderId) {
        return validId(orderId) && orderMapper != null ? orderMapper.selectById(orderId) : null;
    }

    private Long parseLeadId(String businessNo) {
        String normalized = trim(businessNo);
        if (normalized == null || !normalized.startsWith("LEAD-")) {
            return null;
        }
        try {
            return Long.valueOf(normalized.substring("LEAD-".length()));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private Long firstPositiveNumber(String value) {
        return numberAt(value, true);
    }

    private Long lastPositiveNumber(String value) {
        return numberAt(value, false);
    }

    private Long numberAt(String value, boolean first) {
        String normalized = trim(value);
        if (normalized == null) {
            return null;
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("(?:^|:)(\\d+)(?:$|:)").matcher(normalized);
        Long result = null;
        while (matcher.find()) {
            try {
                result = Long.valueOf(matcher.group(1));
                if (first) {
                    return result;
                }
            } catch (NumberFormatException ignored) {
                // 超出 Long 范围的异常事件键不能用于导航，保持无目标比猜测地址更安全。
            }
        }
        return result;
    }

    private boolean validId(Long value) {
        return value != null && value > 0;
    }

    @Transactional(rollbackFor = Exception.class)
    public void markRead(Long userId, Long recipientId) {
        requireOwned(userId, recipientId);
        mapper.markRead(userId, recipientId);
    }

    @Transactional(rollbackFor = Exception.class)
    public int markAllRead(Long userId) {
        if (userId == null) {
            throw new ServiceException("后台登录用户不存在");
        }
        return mapper.markAllRead(userId);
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
