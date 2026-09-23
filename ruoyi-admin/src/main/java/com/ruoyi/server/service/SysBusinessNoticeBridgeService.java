package com.ruoyi.server.service;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.ruoyi.server.mapper.SysBusinessNoticeMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.SysNotice;
import com.ruoyi.system.service.ISysNoticeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

/**
 * 将业务员端、门店端共同使用的通知场景同步到若依后台公告。
 *
 * <p>业务通知继续镜像为 sys_notice，同时通过独立收件表记录角色、已读、处理、转派和超时状态；
 * 场景与业务单号的唯一关联保证同一业务事件向多名 App 收件人分发时，后台只出现一条通知。</p>
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class SysBusinessNoticeBridgeService
{
    private static final int NOTICE_TITLE_MAX_LENGTH = 50;
    private static final String DEPT_VEHICLE = "车源部";
    private static final String DEPT_FINANCE = "金融部";
    private static final String DEPT_INSURANCE = "保险部";
    private static final String DEPT_AFTER_SALES = "售后部";
    private static final String DEPT_ACCOUNTING = "财务部";

    private final ISysNoticeService sysNoticeService;
    private final SysBusinessNoticeMapper sysBusinessNoticeMapper;

    /** 业务收件箱是可选的迁移能力；旧环境仍可继续使用 sys_notice 部门范围。 */
    @Autowired(required = false)
    private SysBusinessNoticeRecipientService recipientService;

    /**
     * 同步一条业务事件到后台通知中心。
     *
     * <p>必须同时存在业务场景、稳定的业务单号和渲染后的通知文案；缺少任一项时无法安全地
     * 去重或展示，直接跳过，不能用收件人编号代替业务单号而把同一事件拆成多条后台消息。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public void publish(String sceneCode, String outId, String title, String content)
    {
        publish(sceneCode, outId, title, content, null, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public void publish(String sceneCode, String outId, String title, String content,
                        Long storeId, String businessNo)
    {
        if ("store_agent_upgrade_submitted".equals(sceneCode)) {
            // 区域资格由拥有后台审核权限的管理员办理；没有专属业务部门，不能误投给车源或财务岗位。
            publishToDepartments(sceneCode, outId, List.of(), title, content,
                deriveMetadata(sceneCode, outId), true);
            return;
        }
        List<String> departmentNames = resolveDepartmentNames(sceneCode, outId);
        if (departmentNames == null)
        {
            return;
        }
        publishToDepartments(sceneCode, outId, departmentNames, title, content, storeId, businessNo);
    }

    /**
     * 将一条业务通知发送给调用方明确指定的后台部门。
     *
     * <p>订单编排需要根据当前可办理任务选择金融、保险、牌证、车源或财务部门，无法仅通过
     * 粗粒度场景编码静态推断。显式部门列表为空时直接跳过；仅管理员专属场景可以在明确指定
     * includeSuperAdmin 时不绑定部门，避免范围记录缺失后退化成全员公告。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public void publishToDepartments(String sceneCode, String outId, List<String> departmentNames,
                                     String title, String content)
    {
        publishToDepartments(sceneCode, outId, departmentNames, title, content, deriveMetadata(sceneCode, outId), false);
    }

    /**
     * 对少数需要系统管理员共同跟进的部门待办显式增加管理员收件人。
     * 该开关由具体业务场景调用，不能改变普通订单任务的既有收件人范围。
     */
    @Transactional(rollbackFor = Exception.class)
    public void publishToDepartments(String sceneCode, String outId, List<String> departmentNames,
                                     String title, String content, boolean includeSuperAdmin)
    {
        publishToDepartments(sceneCode, outId, departmentNames, title, content,
            deriveMetadata(sceneCode, outId), includeSuperAdmin);
    }

    /** Publishes with producer-supplied business metadata when the aggregate has already been loaded. */
    @Transactional(rollbackFor = Exception.class)
    public void publishToDepartments(String sceneCode, String outId, List<String> departmentNames,
                                     String title, String content, Long storeId, String businessNo)
    {
        EventMetadata derived = deriveMetadata(sceneCode, outId);
        EventMetadata metadata = new EventMetadata(derived.eventCode(), derived.businessType(), derived.aggregateType(),
            derived.aggregateId(), businessNo == null ? derived.businessNo() : businessNo,
            storeId == null ? derived.storeId() : storeId, derived.priority(), derived.requiresAction(),
            derived.redirectPath(), derived.eventVersion());
        publishToDepartments(sceneCode, outId, departmentNames, title, content, metadata, false);
    }

    private void publishToDepartments(String sceneCode, String outId, List<String> departmentNames,
                                      String title, String content, EventMetadata metadata, boolean includeSuperAdmin)
    {
        // 迁移脚本可以独立于应用发布执行。表未就绪时只禁用后台镜像，不能阻断 App
        // 已有的短信、微信或站内消息分发；下一次调用会重新检测，迁移后无需重启即可启用。
        if (sysBusinessNoticeMapper.selectBusinessNoticeTableCount() < 3)
        {
            log.warn("后台业务通知迁移表尚未完成，跳过场景 {} 的若依公告镜像", sceneCode);
            return;
        }
        if (StringUtils.isEmpty(sceneCode) || StringUtils.isEmpty(outId)
            || StringUtils.isEmpty(title) || StringUtils.isEmpty(content) || departmentNames == null)
        {
            return;
        }
        List<String> normalizedDepartmentNames = departmentNames.stream()
            .filter(Objects::nonNull)
            .map(String::trim)
            .filter(StringUtils::isNotEmpty)
            .distinct()
            .toList();
        if (normalizedDepartmentNames.isEmpty() && !includeSuperAdmin)
        {
            return;
        }

        // 唯一键先占位再创建公告；并发分发时只有抢到占位的一方会插入 sys_notice。
        if (sysBusinessNoticeMapper.claimBusinessEvent(sceneCode, outId, metadata.eventCode(), metadata.businessType(),
            metadata.aggregateType(), metadata.aggregateId(), metadata.businessNo(), metadata.storeId(),
            metadata.priority(), metadata.requiresAction(), metadata.redirectPath(), metadata.eventVersion()) == 0)
        {
            return;
        }

        SysNotice notice = new SysNotice();
        notice.setNoticeTitle(StringUtils.substring(title.trim(), 0, NOTICE_TITLE_MAX_LENGTH));
        notice.setNoticeContent(toSafeNoticeContent(content));
        notice.setNoticeType("1");
        notice.setStatus("0");
        notice.setCreateBy("system");
        if (sysNoticeService.insertNotice(notice) != 1 || notice.getNoticeId() == null)
        {
            throw new ServiceException("创建后台业务通知失败");
        }
        if (sysBusinessNoticeMapper.bindBusinessEventNotice(sceneCode, outId, notice.getNoticeId()) != 1)
        {
            throw new ServiceException("绑定后台业务通知失败");
        }

        if (!normalizedDepartmentNames.isEmpty()) {
            int boundDepartments = sysBusinessNoticeMapper.insertNoticeDepartments(
                notice.getNoticeId(), normalizedDepartmentNames);
            if (boundDepartments != normalizedDepartmentNames.size()) {
                // 部门缺失时整体回滚，防止一条本应定向的业务通知因范围为空而退化成全员可见。
                throw new ServiceException("后台业务通知部门范围配置不完整");
            }
        }
        if (recipientService != null) {
            int recipientCount = recipientService.createRecipients(notice.getNoticeId(),
                resolveRoleKeys(sceneCode, outId, normalizedDepartmentNames),
                includeSuperAdmin || shouldIncludeSuperAdmin(sceneCode),
                resolveDueTime(sceneCode),
                resolveRoleTitles(sceneCode, outId, title, normalizedDepartmentNames),
                resolveRoleContents(sceneCode, outId, content, normalizedDepartmentNames),
                resolveInitialProcessStatus(sceneCode, outId));
            // 可办理待办必须至少落到一名已启用且部门、岗位都匹配的用户。否则公告虽然写入，
            // 实际无人可见，逾期任务也永远不会升级。抛出异常会回滚本次镜像，由 Outbox 退避重试；
            // 重试耗尽后现有死信告警会通知超级管理员补齐岗位授权。纯通知类消息允许无收件人，
            // 以保留人员调整期间的业务历史，而不把公告类信息错误升级为投递故障。
            if (metadata.requiresAction() && recipientCount == 0) {
                throw new ServiceException("后台业务待办没有匹配的有效接收人，请检查部门和岗位授权");
            }
        }
    }

    /** Updates all recipient rows for one completed business event without altering ordinary system notices. */
    public void processBusinessEvent(Long userId, String sceneCode, String outId, String status, String remark) {
        if (recipientService == null || sysBusinessNoticeMapper.selectBusinessNoticeTableCount() < 3) {
            return;
        }
        recipientService.processByBusinessEvent(userId, sceneCode, outId, status, remark);
    }

    /** Closes every outstanding phase notification under one server-owned business event prefix. */
    public void processBusinessEventsByOutIdPrefix(Long userId, String sceneCode, String outIdPrefix,
                                                   String status, String remark) {
        if (recipientService == null || sysBusinessNoticeMapper.selectBusinessNoticeTableCount() < 3) {
            return;
        }
        recipientService.processByBusinessEventPrefix(userId, sceneCode, outIdPrefix, status, remark);
    }

    /**
     * Reopens only the manager-facing copy of an overdue task as unread. This leaves ordinary system notices and
     * completed business events untouched, while allowing the existing task completion callback to close the reminder.
     */
    public int escalateOverdueManagerRecipients() {
        if (recipientService == null || sysBusinessNoticeMapper.selectBusinessNoticeTableCount() < 3) {
            return 0;
        }
        return recipientService.escalateOverdueManagerRecipients();
    }

    /**
     * 返回场景对应的后台处理部门。未登记的场景返回 null，宁可暂不通知，也不能意外向全员泄露业务信息。
     * 金融部处理贷款资料和审批，财务部处理订单收款、佣金、业绩和权益结算，因此两者不能混用。
     */
    private List<String> resolveDepartmentNames(String sceneCode, String outId)
    {
        return switch (sceneCode)
        {
            case "order" -> resolveOrderDepartmentNames(outId);
            case "lead" -> List.of(DEPT_VEHICLE);
            case "after_sale" -> List.of(DEPT_AFTER_SALES);
            case "insurance_renewal" -> List.of(DEPT_INSURANCE);
            case "withdrawal" -> resolveWithdrawalDepartmentNames(outId);
            case "commission", "performance", "benefit" -> List.of(DEPT_ACCOUNTING);
            case "system_announcement", "exception" -> List.of(DEPT_VEHICLE, DEPT_FINANCE,
                "牌证部", DEPT_INSURANCE, DEPT_AFTER_SALES, DEPT_ACCOUNTING);
            default -> null;
        };
    }

    /**
     * 订单阶段必须按真实职责路由，避免每条普通订单消息同时广播给车源和财务岗位。
     * 未识别的历史业务键继续保留原有双部门范围，确保迁移前事件仍有人可见。
     */
    private List<String> resolveOrderDepartmentNames(String outId)
    {
        if (outId == null)
        {
            return List.of(DEPT_VEHICLE, DEPT_ACCOUNTING);
        }
        if (outId.startsWith("order-paid:") || outId.startsWith("order-deposit-paid:"))
        {
            return List.of(DEPT_ACCOUNTING);
        }
        if (outId.startsWith("order-cancelled:"))
        {
            return List.of(DEPT_VEHICLE, DEPT_ACCOUNTING);
        }
        if (outId.startsWith("order-created:") || outId.startsWith("order-contract-signed:")
            || outId.startsWith("order-vehicle-allocated:") || outId.startsWith("order-ready-delivery:")
            || outId.startsWith("order-delivered:"))
        {
            return List.of(DEPT_VEHICLE);
        }
        return List.of(DEPT_VEHICLE, DEPT_ACCOUNTING);
    }

    /**
     * 提现审核与付款在组织上也必须隔离。审核由金融部岗位负责，付款由财务部出纳岗位负责；
     * 如果把审核待办同时限定为财务部和审核角色，会在仅配置金融审核人员的部署中生成零收件人，
     * 使 Outbox 一直重试而后台没有可见消息。历史未分阶段的 withdrawal:{id} 记录保留财务部，
     * 以兼容已上线的单阶段处理流程。
     */
    private List<String> resolveWithdrawalDepartmentNames(String outId)
    {
        if (outId != null && outId.startsWith("withdrawal:audit:"))
        {
            return List.of(DEPT_FINANCE);
        }
        return List.of(DEPT_ACCOUNTING);
    }

    /**
     * 将六部门映射到实际岗位角色。角色收件人与 sys_notice 的部门范围同时生效，
     * 因此同一部门的普通员工、负责人和超级管理员可以获得不同的处理范围。
     */
    private List<String> resolveRoleKeys(String sceneCode, String outId, List<String> departmentNames)
    {
        if ("exception".equals(sceneCode)) {
            // System-level failures are reserved for the real admin role and must not fan out to business roles.
            return List.of();
        }
        // 提现的审核与付款是两个独立待办阶段：审核岗只处理 audit 事件，付款岗只处理 payment 事件。
        // 兼容已经落库的旧 withdrawal:{id} 事件时仍保留原岗位范围，避免上线迁移前的历史待办无人可见。
        if ("withdrawal".equals(sceneCode) && outId != null) {
            if (outId.startsWith("withdrawal:audit:")) {
                return List.of("biz_finance_staff", "biz_finance_manager");
            }
            if (outId.startsWith("withdrawal:payment:")) {
                return List.of("biz_finance_accounting_staff");
            }
        }
        java.util.LinkedHashSet<String> keys = new java.util.LinkedHashSet<>();
        for (String department : departmentNames) {
            switch (department) {
                case DEPT_VEHICLE -> keys.addAll(List.of("biz_vehicle_staff", "biz_vehicle_manager"));
                case DEPT_FINANCE -> keys.addAll(List.of("biz_finance_staff", "biz_finance_manager"));
                case "牌证部" -> keys.addAll(List.of("biz_license_staff", "biz_license_manager"));
                case DEPT_INSURANCE -> keys.addAll(List.of("biz_insurance_staff", "biz_insurance_manager"));
                case DEPT_AFTER_SALES -> keys.addAll(List.of("biz_after_sales_staff", "biz_after_sales_manager"));
                case DEPT_ACCOUNTING -> keys.addAll(List.of("biz_finance_accounting_staff", "biz_finance_accounting_manager"));
                default -> { }
            }
        }
        // 未登记的旧场景仍由部门范围控制，不能因为没有岗位映射而退化为全员公告。
        return List.copyOf(keys);
    }

    private java.util.Map<String, String> resolveRoleTitles(String sceneCode, String outId, String title,
                                                             List<String> departmentNames) {
        if (!"withdrawal".equals(sceneCode) && !"order".equals(sceneCode)
            && !"order_department_task".equals(sceneCode)
            && !"after_sale".equals(sceneCode) && !"lead".equals(sceneCode)) {
            return java.util.Map.of();
        }
        java.util.Map<String, String> result = new java.util.LinkedHashMap<>();
        for (String role : resolveRoleKeys(sceneCode, outId, departmentNames)) {
            result.put(role, role.endsWith("_manager") ? title + "（部门待办）" : title + "（请及时处理）");
        }
        return result;
    }

    private java.util.Map<String, String> resolveRoleContents(String sceneCode, String outId, String content,
                                                               List<String> departmentNames) {
        if (!"withdrawal".equals(sceneCode) && !"order".equals(sceneCode)
            && !"order_department_task".equals(sceneCode)
            && !"after_sale".equals(sceneCode) && !"lead".equals(sceneCode)) {
            return java.util.Map.of();
        }
        java.util.Map<String, String> result = new java.util.LinkedHashMap<>();
        for (String role : resolveRoleKeys(sceneCode, outId, departmentNames)) {
            result.put(role, role.endsWith("_manager")
                ? content + "请督促部门人员在时限内完成。"
                : content + "请按岗位权限及时处理。");
        }
        return result;
    }

    private boolean shouldIncludeSuperAdmin(String sceneCode)
    {
        // 超级管理员只接收系统级异常和升级事件，普通提现、订单与工单仍由对应岗位处理。
        return "exception".equals(sceneCode);
    }

    private java.time.LocalDateTime resolveDueTime(String sceneCode)
    {
        return switch (sceneCode) {
            case "withdrawal", "order", "order_department_task", "after_sale" ->
                java.time.LocalDateTime.now().plusDays(1);
            case "exception" -> java.time.LocalDateTime.now().plusHours(4);
            default -> null;
        };
    }

    /**
     * Only operational workflows create actionable backend tasks. Settlement, performance, benefit, renewal and
     * announcement events are informational and therefore enter the inbox as already completed.
     */
    private String resolveInitialProcessStatus(String sceneCode, String outId)
    {
        return switch (sceneCode)
        {
            case "order", "order_department_task", "after_sale", "withdrawal", "exception",
                "store_agent_upgrade_submitted" -> "pending";
            // 分配和状态变化是历史告知；只有跟进计划逾期需要后台人员实际处理。
            case "lead" -> outId != null && outId.startsWith("lead-followup-overdue:")
                ? "pending" : "completed";
            default -> "completed";
        };
    }

    /**
     * 后台详情页沿用若依公告的富文本渲染方式，而业务模板参数中包含客户姓名、车型、工单标题等外部输入。
     * 业务通知只按纯文本展示，先转义 HTML 再保留换行，避免任意模板参数通过 v-html 进入后台页面。
     */
    private String toSafeNoticeContent(String content)
    {
        return HtmlUtils.htmlEscape(content).replace("\r\n", "\n").replace("\n", "<br/>");
    }

    private EventMetadata deriveMetadata(String sceneCode, String outId) {
        String[] segments = outId == null ? new String[0] : outId.split(":");
        String eventToken = segments.length == 0 ? sceneCode : segments[0];
        String aggregateType = switch (sceneCode) {
            case "order", "order_department_task" -> "car_order";
            case "lead" -> "sales_lead";
            case "after_sale" -> outId != null && outId.startsWith("maintenance-order:")
                ? "maintenance_order"
                : outId != null && outId.startsWith("rescue-order:")
                    ? "rescue_order" : "after_sale_case";
            case "withdrawal" -> "withdrawal";
            case "commission" -> "commission_settlement";
            case "store_agent_upgrade_submitted" -> "region_promotion_application";
            default -> sceneCode;
        };
        Long aggregateId = null;
        Matcher matcher = Pattern.compile("(?:^|:)(\\d+)(?:$|:)").matcher(outId == null ? "" : outId);
        if (matcher.find()) {
            try {
                aggregateId = Long.valueOf(matcher.group(1));
            } catch (NumberFormatException ignored) {
                // Keep metadata nullable when an external business key is not numeric.
            }
        }
        String eventVersion = segments.length > 1 ? segments[segments.length - 1] : null;
        boolean requiresAction = "pending".equals(resolveInitialProcessStatus(sceneCode, outId));
        String priority = "exception".equals(sceneCode) ? "urgent"
            : requiresAction && Set.of("withdrawal", "order", "order_department_task", "after_sale").contains(sceneCode)
                ? "high" : "normal";
        String redirectPath = "exception".equals(sceneCode) ? "/business-outbox"
            : aggregateId == null ? null : switch (sceneCode) {
            case "order", "order_department_task" -> "/dist/order/detail?id=" + aggregateId;
            case "lead" -> "/salesman/lead/detail?id=" + aggregateId;
            case "after_sale" -> outId != null && outId.startsWith("maintenance-order:")
                ? "/dist/serviceOrder?orderType=maintenance&orderId=" + aggregateId
                : outId != null && outId.startsWith("rescue-order:")
                    ? "/dist/serviceOrder?orderType=rescue&orderId=" + aggregateId
                    : "/dist/afterSale/detail?id=" + aggregateId;
            case "withdrawal" -> "/dist/finance/withdrawal?id=" + aggregateId;
            case "store_agent_upgrade_submitted" -> "/distCompanyAgent/storeAgentUpgrade";
            default -> null;
        };
        return new EventMetadata(sceneCode + "." + eventToken, sceneCode, aggregateType, aggregateId, null, null,
            priority, requiresAction, redirectPath, eventVersion);
    }

    private record EventMetadata(String eventCode, String businessType, String aggregateType, Long aggregateId,
                                 String businessNo, Long storeId, String priority, boolean requiresAction,
                                 String redirectPath, String eventVersion) { }
}
