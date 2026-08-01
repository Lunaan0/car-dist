package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderFlowLog;
import com.ruoyi.backend.entity.domain.DistMessageNotifyLog;
import com.ruoyi.backend.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.DistOpsTracePageDTO;
import com.ruoyi.backend.entity.vo.DistOpsTraceVO;
import com.ruoyi.backend.mapper.CarOrderFlowLogMapper;
import com.ruoyi.backend.mapper.DistMessageNotifyLogMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistReferralIncomeDetailMapper;
import com.ruoyi.backend.mapper.DistReferralRecordMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.backend.service.DistAccessScopeService;
import com.ruoyi.backend.utils.DistUserDisplayUtils;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.MoneyUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.DateUtils;
import com.ruoyi.system.domain.SysOperLog;
import com.ruoyi.system.mapper.SysOperLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 运营追踪流水聚合器。
 *
 * <p>负责把系统操作、订单变更、佣金和消息发送四类异构数据映射为统一时间线，
 * 并在查询和统计时执行相同的数据权限口径。该组件不持久化业务数据。</p>
 */
@Component
@RequiredArgsConstructor
class OpsTraceAggregator {

    private static final String TRACE_OPERATION = "operation";
    private static final String TRACE_ORDER_CHANGE = "order_change";
    private static final String TRACE_COMMISSION = "commission";
    private static final String TRACE_MESSAGE = "message";
    private static final String TRACE_ALL = "all";

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final DistMessageNotifyLogMapper distMessageNotifyLogMapper;
    private final DistOrderMapper carOrderMapper;
    private final CarOrderFlowLogMapper carOrderFlowLogMapper;
    private final DistReferralRecordMapper distReferralRecordMapper;
    private final DistReferralIncomeDetailMapper distReferralIncomeDetailMapper;
    private final DistUserMapper distUserMapper;
    private final SysOperLogMapper sysOperLogMapper;
    private final DistAccessScopeService distAccessScopeService;

    IPage<DistOpsTraceVO> listTracePage(DistOpsTracePageDTO query) {
        DistOpsTracePageDTO safeQuery = query == null ? new DistOpsTracePageDTO() : query;
        TraceQueryContext context = buildTraceQueryContext(safeQuery);
        List<DistOpsTraceVO> traces = new ArrayList<>();
        String traceType = StringUtils.isEmpty(safeQuery.getTraceType()) ? TRACE_ALL : safeQuery.getTraceType().trim();
        if (TRACE_ALL.equals(traceType) || TRACE_OPERATION.equals(traceType)) {
            traces.addAll(loadOperationTraces(context));
        }
        if (TRACE_ALL.equals(traceType) || TRACE_ORDER_CHANGE.equals(traceType)) {
            traces.addAll(loadOrderChangeTraces(context));
        }
        if (TRACE_ALL.equals(traceType) || TRACE_COMMISSION.equals(traceType)) {
            traces.addAll(loadCommissionTraces(context));
        }
        if (TRACE_ALL.equals(traceType) || TRACE_MESSAGE.equals(traceType)) {
            traces.addAll(loadMessageTraces(context));
        }
        traces.sort((left, right) -> compareOccurredTime(left.getOccurredTime(), right.getOccurredTime()));
        return toPage(traces, PageUtils.normalizePageNum(safeQuery.getPageNum()),
            PageUtils.normalizePageSize(safeQuery.getPageSize(), 10, 100));
    }

    TraceCounts countTraces() {
        TraceQueryContext context = buildTraceQueryContext(new DistOpsTracePageDTO());
        return new TraceCounts(
            countOperationTraces(context),
            countOrderChangeTraces(context),
            countCommissionTraces(context),
            countMessageTraces(context)
        );
    }

    private int compareOccurredTime(LocalDateTime leftTime, LocalDateTime rightTime) {
        if (leftTime == null && rightTime == null) {
            return 0;
        }
        if (leftTime == null) {
            return 1;
        }
        if (rightTime == null) {
            return -1;
        }
        return rightTime.compareTo(leftTime);
    }

    private List<DistOpsTraceVO> loadOperationTraces(TraceQueryContext context) {
        /*
         * sys_oper_log 只保存后台操作人名称，并没有可用于关联分销成员的业务主键。
         * 若按名称猜测归属会把同名账号或未绑定账号的数据错误暴露给非总部成员，
         * 因此该系统级审计日志仅允许具备全量数据权限的总部账号访问。
         */
        if (!context.fullAccess) {
            return Collections.emptyList();
        }
        List<SysOperLog> logs = sysOperLogMapper.selectOperLogList(new SysOperLog());
        List<DistOpsTraceVO> records = new ArrayList<>();
        for (SysOperLog log : logs) {
            LocalDateTime occurredTime = toLocalDateTime(log.getOperTime());
            if (!betweenTime(occurredTime, context.beginTime, context.endTime)) {
                continue;
            }
            if (!containsKeyword(context.keyword, log.getTitle(), log.getOperName(), log.getOperUrl(), log.getOperParam())) {
                continue;
            }
            DistOpsTraceVO vo = new DistOpsTraceVO();
            vo.setTraceType(TRACE_OPERATION);
            vo.setTraceTypeName("操作日志");
            vo.setTraceId(String.valueOf(log.getOperId()));
            vo.setBusinessNo(null);
            vo.setTitle(safeValue(log.getTitle()));
            vo.setContent(buildOperationTraceContent(log));
            vo.setOperatorName(log.getOperName());
            vo.setSubjectName(null);
            vo.setStatus(Objects.equals(log.getStatus(), 0) ? "正常" : "异常");
            vo.setOccurredTime(occurredTime);
            records.add(vo);
        }
        return records;
    }

    private List<DistOpsTraceVO> loadOrderChangeTraces(TraceQueryContext context) {
        LambdaQueryWrapper<CarOrderFlowLog> wrapper = new LambdaQueryWrapper<>();
        wrapper.ge(context.beginTime != null, CarOrderFlowLog::getCreateTime, context.beginTime);
        wrapper.le(context.endTime != null, CarOrderFlowLog::getCreateTime, context.endTime);
        wrapper.orderByDesc(CarOrderFlowLog::getCreateTime).orderByDesc(CarOrderFlowLog::getId);
        List<CarOrderFlowLog> logs = carOrderFlowLogMapper.selectList(wrapper);
        if (logs.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Long, CarOrder> orderMap = loadOrderMap(logs.stream().map(CarOrderFlowLog::getOrderId).collect(Collectors.toSet()));
        Map<Long, DistUser> customerMap = loadUserMap(orderMap.values().stream()
            .map(this::resolveCustomerUserId).collect(Collectors.toSet()));
        List<DistOpsTraceVO> records = new ArrayList<>();
        for (CarOrderFlowLog log : logs) {
            CarOrder order = orderMap.get(log.getOrderId());
            if (!isUserAccessible(context.scopedUserIds, order == null ? null : order.getUserId())) {
                continue;
            }
            DistUser customer = customerMap.get(resolveCustomerUserId(order));
            String subjectName = customer != null ? DistUserDisplayUtils.displayNameOrDash(customer)
                : safeValue(order == null ? null : order.getOrderNo());
            if (!containsKeyword(context.keyword, order == null ? null : order.getOrderNo(),
                log.getOperatorName(), log.getStepDesc(), log.getRemark(), subjectName)) {
                continue;
            }
            DistOpsTraceVO vo = new DistOpsTraceVO();
            vo.setTraceType(TRACE_ORDER_CHANGE);
            vo.setTraceTypeName("订单变更");
            vo.setTraceId(String.valueOf(log.getId()));
            vo.setBusinessNo(order == null ? null : order.getOrderNo());
            vo.setTitle("订单节点变更");
            vo.setContent(safeValue(log.getStepDesc()) + " / " + safeValue(log.getRemark()));
            vo.setOperatorName(log.getOperatorName());
            vo.setSubjectName(subjectName);
            vo.setStatus(log.getStepStatus() == null ? "-" : safeValue(log.getStepStatus().name()));
            vo.setOccurredTime(log.getCreateTime());
            records.add(vo);
        }
        return records;
    }

    private List<DistOpsTraceVO> loadCommissionTraces(TraceQueryContext context) {
        LambdaQueryWrapper<DistReferralIncomeDetail> wrapper = new LambdaQueryWrapper<>();
        wrapper.ge(context.beginDate != null, DistReferralIncomeDetail::getCreateTime, context.beginDate);
        wrapper.le(context.endDate != null, DistReferralIncomeDetail::getCreateTime, context.endDate);
        wrapper.orderByDesc(DistReferralIncomeDetail::getCreateTime).orderByDesc(DistReferralIncomeDetail::getId);
        List<DistReferralIncomeDetail> incomes = distReferralIncomeDetailMapper.selectList(wrapper);
        if (incomes.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Long, DistUser> userMap = loadUserMap(incomes.stream()
            .map(DistReferralIncomeDetail::getUserId).collect(Collectors.toSet()));
        Map<Long, DistReferralRecord> referralMap = loadReferralMap(incomes.stream()
            .map(DistReferralIncomeDetail::getReferralRecordId).collect(Collectors.toSet()));
        List<DistOpsTraceVO> records = new ArrayList<>();
        for (DistReferralIncomeDetail income : incomes) {
            if (!isUserAccessible(context.scopedUserIds, income.getUserId())) {
                continue;
            }
            DistUser user = userMap.get(income.getUserId());
            DistReferralRecord referralRecord = referralMap.get(income.getReferralRecordId());
            if (!containsKeyword(context.keyword, income.getBusinessNo(), income.getIncomeType(),
                referralRecord == null ? null : referralRecord.getRefereeName(),
                DistUserDisplayUtils.displayNameOrDash(user))) {
                continue;
            }
            DistOpsTraceVO vo = new DistOpsTraceVO();
            vo.setTraceType(TRACE_COMMISSION);
            vo.setTraceTypeName("佣金流水");
            vo.setTraceId(String.valueOf(income.getId()));
            vo.setBusinessNo(income.getBusinessNo());
            vo.setTitle(resolveIncomeTypeName(income.getIncomeType()));
            vo.setContent("金额=" + centsToYuanText(income.getAmountCents()) + "，来源="
                + safeValue(referralRecord == null ? null : referralRecord.getRefereeName()));
            vo.setOperatorName(safeValue(income.getSourceRole()));
            vo.setSubjectName(DistUserDisplayUtils.displayNameOrDash(user));
            vo.setStatus(safeValue(income.getIncomeStatus()));
            vo.setOccurredTime(toLocalDateTime(income.getCreateTime()));
            records.add(vo);
        }
        return records;
    }

    private List<DistOpsTraceVO> loadMessageTraces(TraceQueryContext context) {
        LambdaQueryWrapper<DistMessageNotifyLog> wrapper = new LambdaQueryWrapper<>();
        wrapper.ge(context.beginDate != null, DistMessageNotifyLog::getCreateTime, context.beginDate);
        wrapper.le(context.endDate != null, DistMessageNotifyLog::getCreateTime, context.endDate);
        wrapper.orderByDesc(DistMessageNotifyLog::getCreateTime).orderByDesc(DistMessageNotifyLog::getId);
        applyScopedUserFilter(wrapper, DistMessageNotifyLog::getId,
            DistMessageNotifyLog::getReceiverUserId, context.scopedUserIds);
        List<DistMessageNotifyLog> logs = distMessageNotifyLogMapper.selectList(wrapper);
        List<DistOpsTraceVO> records = new ArrayList<>();
        for (DistMessageNotifyLog log : logs) {
            if (!containsKeyword(context.keyword, log.getSceneName(), log.getReceiverName(),
                log.getReceiverPhone(), log.getOutId())) {
                continue;
            }
            DistOpsTraceVO vo = new DistOpsTraceVO();
            vo.setTraceType(TRACE_MESSAGE);
            vo.setTraceTypeName("消息推送");
            vo.setTraceId(String.valueOf(log.getId()));
            vo.setBusinessNo(log.getOutId());
            vo.setTitle(safeValue(log.getSceneName()));
            vo.setContent(buildMessageTraceContent(log));
            vo.setOperatorName(log.getCreateBy());
            vo.setSubjectName(log.getReceiverName());
            vo.setStatus(resolveDispatchStatusName(log.getDispatchStatus()));
            vo.setOccurredTime(toLocalDateTime(log.getCreateTime()));
            records.add(vo);
        }
        return records;
    }

    private long countOperationTraces(TraceQueryContext context) {
        return context.fullAccess ? sysOperLogMapper.countOperLogList() : 0L;
    }

    private long countOrderChangeTraces(TraceQueryContext context) {
        LambdaQueryWrapper<CarOrderFlowLog> wrapper = new LambdaQueryWrapper<>();
        wrapper.ge(context.beginTime != null, CarOrderFlowLog::getCreateTime, context.beginTime);
        wrapper.le(context.endTime != null, CarOrderFlowLog::getCreateTime, context.endTime);
        List<CarOrderFlowLog> logs = carOrderFlowLogMapper.selectList(wrapper);
        if (logs.isEmpty()) {
            return 0L;
        }
        Map<Long, CarOrder> orderMap = loadOrderMap(logs.stream()
            .map(CarOrderFlowLog::getOrderId).collect(Collectors.toSet()));
        return logs.stream()
            .map(log -> orderMap.get(log.getOrderId()))
            .filter(order -> isUserAccessible(context.scopedUserIds, order == null ? null : order.getUserId()))
            .count();
    }

    private long countCommissionTraces(TraceQueryContext context) {
        LambdaQueryWrapper<DistReferralIncomeDetail> wrapper = new LambdaQueryWrapper<>();
        wrapper.ge(context.beginDate != null, DistReferralIncomeDetail::getCreateTime, context.beginDate);
        wrapper.le(context.endDate != null, DistReferralIncomeDetail::getCreateTime, context.endDate);
        applyScopedUserFilter(wrapper, DistReferralIncomeDetail::getId,
            DistReferralIncomeDetail::getUserId, context.scopedUserIds);
        return distReferralIncomeDetailMapper.selectCount(wrapper);
    }

    private long countMessageTraces(TraceQueryContext context) {
        LambdaQueryWrapper<DistMessageNotifyLog> wrapper = new LambdaQueryWrapper<>();
        wrapper.ge(context.beginDate != null, DistMessageNotifyLog::getCreateTime, context.beginDate);
        wrapper.le(context.endDate != null, DistMessageNotifyLog::getCreateTime, context.endDate);
        applyScopedUserFilter(wrapper, DistMessageNotifyLog::getId,
            DistMessageNotifyLog::getReceiverUserId, context.scopedUserIds);
        return distMessageNotifyLogMapper.selectCount(wrapper);
    }

    private <T> void applyScopedUserFilter(LambdaQueryWrapper<T> wrapper, SFunction<T, Long> idColumn,
                                           SFunction<T, Long> userIdColumn, Set<Long> scopedUserIds) {
        if (scopedUserIds == null) {
            return;
        }
        if (scopedUserIds.isEmpty()) {
            wrapper.eq(idColumn, -1L);
            return;
        }
        wrapper.in(userIdColumn, scopedUserIds);
    }

    private TraceQueryContext buildTraceQueryContext(DistOpsTracePageDTO query) {
        LocalDateTime beginTime = parseDateTime(query.getBeginTime(), false);
        LocalDateTime endTime = parseDateTime(query.getEndTime(), true);
        boolean fullAccess = distAccessScopeService.hasFullAccess();
        return new TraceQueryContext(
            beginTime,
            endTime,
            DateUtils.toDate(beginTime),
            DateUtils.toDate(endTime),
            query.getKeyword(),
            loadScopedUserIdSet(fullAccess),
            fullAccess
        );
    }

    private Set<Long> loadScopedUserIdSet(boolean fullAccess) {
        if (fullAccess) {
            return null;
        }
        List<Long> scopedUserIds = distAccessScopeService.resolveScopedUserIds(true);
        return scopedUserIds == null ? Collections.emptySet() : new LinkedHashSet<>(scopedUserIds);
    }

    private boolean isUserAccessible(Set<Long> scopedUserIds, Long userId) {
        return scopedUserIds == null || (userId != null && scopedUserIds.contains(userId));
    }

    private Map<Long, CarOrder> loadOrderMap(Collection<Long> orderIds) {
        Set<Long> validIds = normalizeIds(orderIds);
        if (validIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return carOrderMapper.selectBatchIds(validIds).stream()
            .collect(Collectors.toMap(CarOrder::getId, item -> item));
    }

    private Map<Long, DistUser> loadUserMap(Collection<Long> userIds) {
        Set<Long> validIds = normalizeIds(userIds);
        if (validIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return distUserMapper.selectBatchIds(validIds).stream()
            .collect(Collectors.toMap(DistUser::getId, item -> item));
    }

    /** 客户身份优先使用 customerUserId，历史订单缺失时回退到 userId。 */
    private Long resolveCustomerUserId(CarOrder order) {
        if (order == null) {
            return null;
        }
        return order.getCustomerUserId() != null ? order.getCustomerUserId() : order.getUserId();
    }

    private Map<Long, DistReferralRecord> loadReferralMap(Collection<Long> referralIds) {
        Set<Long> validIds = normalizeIds(referralIds);
        if (validIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return distReferralRecordMapper.selectBatchIds(validIds).stream()
            .collect(Collectors.toMap(DistReferralRecord::getId, item -> item));
    }

    private Set<Long> normalizeIds(Collection<Long> ids) {
        if (ids == null) {
            return Collections.emptySet();
        }
        return ids.stream().filter(Objects::nonNull)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** 四类来源合并后无法直接使用数据库分页，因此在统一排序后执行内存分页。 */
    private <T> IPage<T> toPage(List<T> source, int pageNum, int pageSize) {
        Page<T> page = new Page<>(pageNum, pageSize, source.size());
        if (source.isEmpty()) {
            page.setRecords(Collections.emptyList());
            return page;
        }
        int fromIndex = Math.max((pageNum - 1) * pageSize, 0);
        if (fromIndex >= source.size()) {
            page.setRecords(Collections.emptyList());
            return page;
        }
        int toIndex = Math.min(fromIndex + pageSize, source.size());
        page.setRecords(source.subList(fromIndex, toIndex));
        return page;
    }

    /** 同时兼容仅日期和完整时间戳；非法值保持原有行为，按未传时间处理。 */
    private LocalDateTime parseDateTime(String value, boolean endOfDay) {
        if (StringUtils.isEmpty(value)) {
            return null;
        }
        String trimmed = value.trim();
        try {
            if (trimmed.length() == 10) {
                LocalDate date = LocalDate.parse(trimmed, DATE_FORMATTER);
                return endOfDay ? date.atTime(LocalTime.MAX.truncatedTo(ChronoUnit.SECONDS)) : date.atStartOfDay();
            }
            return LocalDateTime.parse(trimmed, DATE_TIME_FORMATTER);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private boolean betweenTime(LocalDateTime value, LocalDateTime beginTime, LocalDateTime endTime) {
        if (value == null) {
            return false;
        }
        if (beginTime != null && value.isBefore(beginTime)) {
            return false;
        }
        return endTime == null || !value.isAfter(endTime);
    }

    private boolean containsKeyword(String keyword, String... values) {
        if (StringUtils.isEmpty(keyword)) {
            return true;
        }
        String target = keyword.trim().toLowerCase(Locale.ROOT);
        for (String value : values) {
            if (value != null && value.toLowerCase(Locale.ROOT).contains(target)) {
                return true;
            }
        }
        return false;
    }

    private String resolveIncomeTypeName(String incomeType) {
        if ("car_order_bonus".equals(incomeType)) {
            return "下单奖励";
        }
        if ("car_delivery_bonus".equals(incomeType)) {
            return "提车补发";
        }
        if ("store_sign_bonus".equals(incomeType)) {
            return "门店签约奖励";
        }
        if ("manager_bonus".equals(incomeType)) {
            return "营销主管奖励";
        }
        if ("milestone_bonus".equals(incomeType)) {
            return "里程碑奖励";
        }
        if ("reverse".equals(incomeType)) {
            return "冲正流水";
        }
        return safeValue(incomeType);
    }

    private String buildMessageTraceContent(DistMessageNotifyLog log) {
        List<String> parts = new ArrayList<>();
        if (Boolean.TRUE.equals(log.getAppPushAttempted())) {
            parts.add("APP:" + (Boolean.TRUE.equals(log.getAppPushSuccess()) ? "成功" : "失败"));
        }
        if (Boolean.TRUE.equals(log.getSmsAttempted())) {
            parts.add("短信:" + (Boolean.TRUE.equals(log.getSmsSuccess()) ? "成功" : "失败"));
        }
        if (Boolean.TRUE.equals(log.getWechatAttempted())) {
            parts.add("微信:" + (Boolean.TRUE.equals(log.getWechatSuccess()) ? "成功" : "失败"));
        }
        if (parts.isEmpty()) {
            parts.add("未命中可发送通道");
        }
        return String.join(" | ", parts);
    }

    private String buildOperationTraceContent(SysOperLog log) {
        List<String> parts = new ArrayList<>();
        if (StringUtils.isNotEmpty(log.getRequestMethod())) {
            parts.add("请求方式：" + log.getRequestMethod());
        }
        if (StringUtils.isNotEmpty(log.getMethod())) {
            parts.add("处理方法：" + log.getMethod());
        }
        return String.join(" | ", parts);
    }

    private String resolveDispatchStatusName(String dispatchStatus) {
        if ("success".equals(dispatchStatus)) {
            return "成功";
        }
        if ("partial_success".equals(dispatchStatus)) {
            return "部分成功";
        }
        if ("failed".equals(dispatchStatus)) {
            return "失败";
        }
        if ("skipped".equals(dispatchStatus)) {
            return "未发送";
        }
        return safeValue(dispatchStatus);
    }

    private String centsToYuanText(Long cents) {
        return MoneyUtils.centsToYuan(cents).toPlainString() + "元";
    }

    private LocalDateTime toLocalDateTime(Date date) {
        if (date == null) {
            return LocalDateTime.now();
        }
        return LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
    }

    private String safeValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    record TraceCounts(long operation, long orderChange, long commission, long message) {
    }

    private record TraceQueryContext(
        LocalDateTime beginTime,
        LocalDateTime endTime,
        Date beginDate,
        Date endDate,
        String keyword,
        Set<Long> scopedUserIds,
        boolean fullAccess
    ) {
    }
}
