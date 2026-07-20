package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderFlowLog;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarOrderRepaymentRecord;
import com.ruoyi.backend.entity.domain.DistMessageNotifyLog;
import com.ruoyi.backend.entity.domain.DistOpsWarningRecord;
import com.ruoyi.backend.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserRole;
import com.ruoyi.backend.entity.dto.DistOpsTracePageDTO;
import com.ruoyi.backend.entity.dto.DistOpsWarningPageDTO;
import com.ruoyi.backend.entity.vo.DistOpsTraceVO;
import com.ruoyi.backend.entity.vo.DistOpsWarningSummaryVO;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.mapper.CarOrderFlowLogMapper;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.CarOrderRepaymentRecordMapper;
import com.ruoyi.backend.mapper.DistMessageNotifyLogMapper;
import com.ruoyi.backend.mapper.DistOpsWarningRecordMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistReferralIncomeDetailMapper;
import com.ruoyi.backend.mapper.DistReferralRecordMapper;
import com.ruoyi.backend.mapper.DistStoreMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.backend.mapper.DistUserRoleMapper;
import com.ruoyi.backend.service.DistAccessScopeService;
import com.ruoyi.backend.service.IDistOpsAlertService;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.SysOperLog;
import com.ruoyi.system.mapper.SysOperLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DistOpsAlertServiceImpl implements IDistOpsAlertService {

    private static final String STATUS_ACTIVE = "active";
    private static final String STATUS_RESOLVED = "resolved";
    private static final String SEVERITY_HIGH = "high";
    private static final String SEVERITY_MEDIUM = "medium";

    private static final String WARNING_STAGNANT_ORDER = "stagnant_order";
    private static final String WARNING_OVERDUE_REPAYMENT = "overdue_repayment";
    private static final String WARNING_INSURANCE_EXPIRED = "insurance_expired";
    private static final String WARNING_MAINTENANCE_DUE = "maintenance_due";
    private static final String WARNING_BENEFIT_EXPIRED = "benefit_expired";
    private static final String WARNING_LEAD_FOLLOW_UP_OVERDUE = "lead_follow_up_overdue";

    private static final String TRACE_OPERATION = "operation";
    private static final String TRACE_ORDER_CHANGE = "order_change";
    private static final String TRACE_COMMISSION = "commission";
    private static final String TRACE_MESSAGE = "message";
    private static final String TRACE_ALL = "all";

    private static final int STAGNANT_ORDER_DAYS = 7;
    private static final int LEAD_FOLLOW_UP_DAYS = 3;

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final DistOpsWarningRecordMapper distOpsWarningRecordMapper;
    private final DistMessageNotifyLogMapper distMessageNotifyLogMapper;
    private final DistOrderMapper carOrderMapper;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final CarOrderRepaymentRecordMapper carOrderRepaymentRecordMapper;
    private final CarOrderFlowLogMapper carOrderFlowLogMapper;
    private final DistReferralRecordMapper distReferralRecordMapper;
    private final DistReferralIncomeDetailMapper distReferralIncomeDetailMapper;
    private final DistUserMapper distUserMapper;
    private final DistStoreMapper distStoreMapper;
    private final DistUserRoleMapper distUserRoleMapper;
    private final SysOperLogMapper sysOperLogMapper;
    private final DistAccessScopeService distAccessScopeService;

    private volatile LocalDateTime lastScanTime;

    /**
     * 基于最近一次任务或人工刷新落库的预警快照，以及当前权限范围内的追踪流水，
     * 组装运营预警首页需要的统计汇总。
     *
     * <p>读取接口不触发全量预警扫描。扫描过程会读取多个业务源并更新共享预警表，
     * 已由定时任务和具备刷新权限的人工入口负责，避免普通查询请求放大为全库读写。</p>
     */
    @Override
    public DistOpsWarningSummaryVO getWarningSummary() {
        DistOpsWarningSummaryVO summary = new DistOpsWarningSummaryVO();
        List<DistOpsWarningRecord> records = listScopedWarnings();
        summary.setTotalActiveCount(records.stream().filter(item -> STATUS_ACTIVE.equals(item.getWarningStatus())).count());
        summary.setHighSeverityCount(records.stream().filter(item -> STATUS_ACTIVE.equals(item.getWarningStatus()) && SEVERITY_HIGH.equals(item.getSeverity())).count());
        summary.setResolvedCount(records.stream().filter(item -> STATUS_RESOLVED.equals(item.getWarningStatus())).count());
        summary.setStagnantOrderCount(countByType(records, WARNING_STAGNANT_ORDER));
        summary.setOverdueRepaymentCount(countByType(records, WARNING_OVERDUE_REPAYMENT));
        summary.setInsuranceExpiredCount(countByType(records, WARNING_INSURANCE_EXPIRED));
        summary.setMaintenanceDueCount(countByType(records, WARNING_MAINTENANCE_DUE));
        summary.setBenefitExpiredCount(countByType(records, WARNING_BENEFIT_EXPIRED));
        summary.setLeadFollowUpOverdueCount(countByType(records, WARNING_LEAD_FOLLOW_UP_OVERDUE));
        TraceQueryContext traceContext = buildTraceQueryContext(new DistOpsTracePageDTO());
        summary.setOperationTraceCount(countOperationTraces(traceContext));
        summary.setOrderChangeTraceCount(countOrderChangeTraces(traceContext));
        summary.setCommissionTraceCount(countCommissionTraces(traceContext));
        summary.setMessageTraceCount(countMessageTraces(traceContext));
        summary.setLastScanTime(lastScanTime);
        return summary;
    }

    /**
     * 查询最近一次扫描落库的预警快照。需要立即重算时，应调用受单独权限保护的刷新接口。
     */
    @Override
    public IPage<DistOpsWarningRecord> listWarningPage(DistOpsWarningPageDTO query) {
        DistOpsWarningPageDTO safeQuery = query == null ? new DistOpsWarningPageDTO() : query;
        Page<DistOpsWarningRecord> page = new Page<>(defaultPageNum(safeQuery.getPageNum()), defaultPageSize(safeQuery.getPageSize()));
        LambdaQueryWrapper<DistOpsWarningRecord> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(StringUtils.isNotEmpty(safeQuery.getWarningType()), DistOpsWarningRecord::getWarningType, safeQuery.getWarningType());
        wrapper.eq(StringUtils.isNotEmpty(safeQuery.getSeverity()), DistOpsWarningRecord::getSeverity, safeQuery.getSeverity());
        wrapper.eq(StringUtils.isNotEmpty(safeQuery.getWarningStatus()), DistOpsWarningRecord::getWarningStatus, safeQuery.getWarningStatus());
        wrapper.and(StringUtils.isNotEmpty(safeQuery.getKeyword()), item -> item
            .like(DistOpsWarningRecord::getBusinessNo, safeQuery.getKeyword())
            .or()
            .like(DistOpsWarningRecord::getSubjectName, safeQuery.getKeyword())
            .or()
            .like(DistOpsWarningRecord::getSubjectPhone, safeQuery.getKeyword())
            .or()
            .like(DistOpsWarningRecord::getStoreName, safeQuery.getKeyword())
            .or()
            .like(DistOpsWarningRecord::getWarningTitle, safeQuery.getKeyword()));
        applyWarningScope(wrapper);
        wrapper.orderByAsc(DistOpsWarningRecord::getWarningStatus)
            .orderByDesc(DistOpsWarningRecord::getLastDetectedTime)
            .orderByDesc(DistOpsWarningRecord::getOverdueDays)
            .orderByDesc(DistOpsWarningRecord::getId);
        return distOpsWarningRecordMapper.selectPage(page, wrapper);
    }

    /**
     * 把操作日志、订单变更、佣金流水、消息发送等多种来源的追踪记录合并成一条时间线，
     * 供前端统一分页展示。
     */
    @Override
    public IPage<DistOpsTraceVO> listTracePage(DistOpsTracePageDTO query) {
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
        traces.sort((left, right) -> {
            LocalDateTime leftTime = left.getOccurredTime();
            LocalDateTime rightTime = right.getOccurredTime();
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
        });
        return toPage(traces, defaultPageNum(safeQuery.getPageNum()), defaultPageSize(safeQuery.getPageSize()));
    }

    /**
     * 从业务源表重新计算所有衍生预警，再把仍然命中的预警更新为激活状态，
     * 同时将已经不再命中的历史预警标记为已解决。
     */
    @Override
    public synchronized void refreshWarnings() {
        LocalDateTime now = LocalDateTime.now();
        Map<String, WarningCandidate> candidateMap = new LinkedHashMap<>();
        // 先把所有规则都扫一遍，统一沉淀成候选预警，后面再做增量落库。
        collectStagnantOrders(candidateMap, now);
        collectOverdueRepayments(candidateMap, now);
        collectExpiredInsurance(candidateMap, now);
        collectMaintenanceDue(candidateMap, now);
        collectExpiredBenefits(candidateMap, now);
        collectLeadFollowUpOverdue(candidateMap, now);

        List<DistOpsWarningRecord> existingRecords = distOpsWarningRecordMapper.selectList(
            Wrappers.<DistOpsWarningRecord>lambdaQuery()
                .in(DistOpsWarningRecord::getWarningType, List.of(
                    WARNING_STAGNANT_ORDER,
                    WARNING_OVERDUE_REPAYMENT,
                    WARNING_INSURANCE_EXPIRED,
                    WARNING_MAINTENANCE_DUE,
                    WARNING_BENEFIT_EXPIRED,
                    WARNING_LEAD_FOLLOW_UP_OVERDUE
                ))
        );
        Map<String, DistOpsWarningRecord> existingMap = existingRecords.stream()
            .collect(Collectors.toMap(DistOpsWarningRecord::getWarningCode, item -> item, (left, right) -> left, LinkedHashMap::new));

        // 候选预警命中：新增则插入，已存在则覆盖最新检测结果。
        for (WarningCandidate candidate : candidateMap.values()) {
            DistOpsWarningRecord record = existingMap.remove(candidate.warningCode);
            if (record == null) {
                record = new DistOpsWarningRecord();
                record.setWarningCode(candidate.warningCode);
                record.setFirstDetectedTime(now);
                record.setCreateBy("system");
                fillWarningRecord(record, candidate, now);
                distOpsWarningRecordMapper.insert(record);
                continue;
            }
            fillWarningRecord(record, candidate, now);
            distOpsWarningRecordMapper.updateById(record);
        }

        // 数据库里剩下但本轮未命中的预警，说明问题已经解除，统一转成已解决。
        for (DistOpsWarningRecord staleRecord : existingMap.values()) {
            if (STATUS_RESOLVED.equals(staleRecord.getWarningStatus())) {
                continue;
            }
            staleRecord.setWarningStatus(STATUS_RESOLVED);
            staleRecord.setResolvedTime(now);
            staleRecord.setUpdateBy("system");
            staleRecord.setUpdateTime(Date.from(now.atZone(ZoneId.systemDefault()).toInstant()));
            distOpsWarningRecordMapper.updateById(staleRecord);
        }
        lastScanTime = now;
    }

    /**
     * 将内存里的预警候选对象映射成数据库实体字段，保证新增和更新走的是同一套赋值规则。
     */
    private void fillWarningRecord(DistOpsWarningRecord record, WarningCandidate candidate, LocalDateTime now) {
        record.setWarningType(candidate.warningType);
        record.setWarningName(candidate.warningName);
        record.setSeverity(candidate.severity);
        record.setWarningStatus(STATUS_ACTIVE);
        record.setBusinessType(candidate.businessType);
        record.setBusinessId(candidate.businessId);
        record.setBusinessNo(candidate.businessNo);
        record.setRelatedOrderId(candidate.relatedOrderId);
        record.setSubjectUserId(candidate.subjectUserId);
        record.setSubjectName(candidate.subjectName);
        record.setSubjectPhone(candidate.subjectPhone);
        record.setStoreId(candidate.storeId);
        record.setStoreName(candidate.storeName);
        record.setRegionText(candidate.regionText);
        record.setWarningTitle(candidate.warningTitle);
        record.setWarningContent(candidate.warningContent);
        record.setMetricValue(candidate.metricValue);
        record.setOverdueDays(candidate.overdueDays);
        record.setLastDetectedTime(now);
        record.setResolvedTime(null);
        record.setUpdateBy("system");
        record.setUpdateTime(Date.from(now.atZone(ZoneId.systemDefault()).toInstant()));
    }

    /**
     * 识别长时间停留在待处理或处理中状态的订单，生成“订单滞留”类预警。
     */
    private void collectStagnantOrders(Map<String, WarningCandidate> candidateMap, LocalDateTime now) {
        Date threshold = toDate(now.minusDays(STAGNANT_ORDER_DAYS));
        List<CarOrder> orders = carOrderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
            .select(CarOrder::getId, CarOrder::getOrderNo, CarOrder::getUserId, CarOrder::getCustomerUserId,
                CarOrder::getStoreId, CarOrder::getOrderStatus, CarOrder::getCreateTime)
            .in(CarOrder::getOrderStatus, CarOrderStatus.PENDING, CarOrderStatus.PROCESSING)
            .le(CarOrder::getCreateTime, threshold));
        if (orders.isEmpty()) {
            return;
        }
        Map<Long, DistUser> userMap = loadUserMap(orders.stream().map(CarOrder::getUserId).collect(Collectors.toSet()));
        Map<Long, DistUser> customerMap = loadUserMap(orders.stream().map(this::resolveCustomerUserId).collect(Collectors.toSet()));
        Map<Long, DistStore> storeMap = loadStoreMap(orders.stream().map(CarOrder::getStoreId).collect(Collectors.toSet()));
        for (CarOrder order : orders) {
            DistUser user = userMap.get(order.getUserId());
            DistUser customer = customerMap.get(resolveCustomerUserId(order));
            DistStore store = storeMap.get(order.getStoreId());
            int overdueDays = daysBetween(toLocalDateTime(order.getCreateTime()).toLocalDate(), now.toLocalDate()) - STAGNANT_ORDER_DAYS;
            candidateMap.put(buildWarningCode(WARNING_STAGNANT_ORDER, "car_order", order.getId()), new WarningCandidate()
                .setWarningCode(buildWarningCode(WARNING_STAGNANT_ORDER, "car_order", order.getId()))
                .setWarningType(WARNING_STAGNANT_ORDER)
                .setWarningName("滞留订单")
                .setSeverity(overdueDays >= 7 ? SEVERITY_HIGH : SEVERITY_MEDIUM)
                .setBusinessType("car_order")
                .setBusinessId(order.getId())
                .setBusinessNo(order.getOrderNo())
                .setRelatedOrderId(order.getId())
                .applySubjectStoreContext(order.getUserId(), user, order.getStoreId(), store)
                .setWarningTitle("订单滞留超过" + STAGNANT_ORDER_DAYS + "天")
                .setWarningContent("订单" + safeValue(order.getOrderNo()) + "当前仍未完结，客户=" + resolveDisplayName(customer) + "，负责人=" + resolveDisplayName(user))
                .setMetricValue("滞留" + Math.max(overdueDays, 0) + "天")
                .setOverdueDays(Math.max(overdueDays, 0)));
        }
    }

    /**
     * 识别已到应还日期但仍未结清的月供记录，并补齐订单、客户、门店等上下文信息。
     */
    private void collectOverdueRepayments(Map<String, WarningCandidate> candidateMap, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        List<CarOrderRepaymentRecord> repayments = carOrderRepaymentRecordMapper.selectList(new LambdaQueryWrapper<CarOrderRepaymentRecord>()
            .select(CarOrderRepaymentRecord::getId, CarOrderRepaymentRecord::getOrderId, CarOrderRepaymentRecord::getPeriodNo,
                CarOrderRepaymentRecord::getDueDate, CarOrderRepaymentRecord::getDueAmountCents, CarOrderRepaymentRecord::getStatus)
            .lt(CarOrderRepaymentRecord::getDueDate, today)
            .ne(CarOrderRepaymentRecord::getStatus, "paid"));
        if (repayments.isEmpty()) {
            return;
        }
        Set<Long> orderIds = repayments.stream().map(CarOrderRepaymentRecord::getOrderId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, CarOrder> orderMap = loadOrderMap(orderIds);
        Map<Long, DistUser> userMap = loadUserMap(orderMap.values().stream().map(CarOrder::getUserId).collect(Collectors.toSet()));
        Map<Long, DistUser> customerMap = loadUserMap(orderMap.values().stream().map(this::resolveCustomerUserId).collect(Collectors.toSet()));
        Map<Long, DistStore> storeMap = loadStoreMap(orderMap.values().stream().map(CarOrder::getStoreId).collect(Collectors.toSet()));
        for (CarOrderRepaymentRecord repayment : repayments) {
            CarOrder order = orderMap.get(repayment.getOrderId());
            if (order == null) {
                continue;
            }
            DistUser user = userMap.get(order.getUserId());
            DistUser customer = customerMap.get(resolveCustomerUserId(order));
            DistStore store = storeMap.get(order.getStoreId());
            int overdueDays = daysBetween(repayment.getDueDate(), today);
            candidateMap.put(buildWarningCode(WARNING_OVERDUE_REPAYMENT, "repayment", repayment.getId()), new WarningCandidate()
                .setWarningCode(buildWarningCode(WARNING_OVERDUE_REPAYMENT, "repayment", repayment.getId()))
                .setWarningType(WARNING_OVERDUE_REPAYMENT)
                .setWarningName("逾期月供")
                .setSeverity(SEVERITY_HIGH)
                .setBusinessType("repayment")
                .setBusinessId(repayment.getId())
                .setBusinessNo(safeValue(order.getOrderNo()) + "-P" + safeValue(repayment.getPeriodNo()))
                .setRelatedOrderId(order.getId())
                .applySubjectStoreContext(order.getUserId(), user, order.getStoreId(), store)
                .setWarningTitle("月供已逾期")
                .setWarningContent("订单" + safeValue(order.getOrderNo()) + "第" + safeValue(repayment.getPeriodNo()) + "期月供未按时支付，客户=" + resolveDisplayName(customer))
                .setMetricValue(centsToYuanText(repayment.getDueAmountCents()))
                .setOverdueDays(overdueDays));
        }
    }

    /**
     * 以订单详情中的保险到期日为准，筛出已经到期的保险记录并生成预警。
     */
    private void collectExpiredInsurance(Map<String, WarningCandidate> candidateMap, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        List<CarOrderInfo> orderInfos = carOrderInfoMapper.selectList(new LambdaQueryWrapper<CarOrderInfo>()
            .select(CarOrderInfo::getOrderId, CarOrderInfo::getInsuranceExpireDate)
            .le(CarOrderInfo::getInsuranceExpireDate, today));
        if (orderInfos.isEmpty()) {
            return;
        }
        Set<Long> orderIds = orderInfos.stream().map(CarOrderInfo::getOrderId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, CarOrder> orderMap = loadOrderMap(orderIds);
        Map<Long, DistUser> userMap = loadUserMap(orderMap.values().stream().map(CarOrder::getUserId).collect(Collectors.toSet()));
        Map<Long, DistUser> customerMap = loadUserMap(orderMap.values().stream().map(this::resolveCustomerUserId).collect(Collectors.toSet()));
        Map<Long, DistStore> storeMap = loadStoreMap(orderMap.values().stream().map(CarOrder::getStoreId).collect(Collectors.toSet()));
        for (CarOrderInfo info : orderInfos) {
            CarOrder order = orderMap.get(info.getOrderId());
            if (order == null) {
                continue;
            }
            DistUser user = userMap.get(order.getUserId());
            DistUser customer = customerMap.get(resolveCustomerUserId(order));
            DistStore store = storeMap.get(order.getStoreId());
            int overdueDays = daysBetween(info.getInsuranceExpireDate(), today);
            candidateMap.put(buildWarningCode(WARNING_INSURANCE_EXPIRED, "car_order_info", info.getOrderId()), new WarningCandidate()
                .setWarningCode(buildWarningCode(WARNING_INSURANCE_EXPIRED, "car_order_info", info.getOrderId()))
                .setWarningType(WARNING_INSURANCE_EXPIRED)
                .setWarningName("到期未续保")
                .setSeverity(overdueDays >= 15 ? SEVERITY_HIGH : SEVERITY_MEDIUM)
                .setBusinessType("car_order_info")
                .setBusinessId(info.getOrderId())
                .setBusinessNo(order.getOrderNo())
                .setRelatedOrderId(order.getId())
                .applySubjectStoreContext(order.getUserId(), user, order.getStoreId(), store)
                .setWarningTitle("保险已到期未续保")
                .setWarningContent("客户" + resolveDisplayName(customer) + "的车险已到期，订单=" + safeValue(order.getOrderNo()) + "，联系电话=" + safeValue(customer == null ? null : customer.getPhone()))
                .setMetricValue(info.getInsuranceExpireDate().format(DATE_FORMATTER))
                .setOverdueDays(overdueDays));
        }
    }

    /**
     * 把剩余保养里程小于等于 0 的车辆视为已超出保养提醒阈值，并记录超出里程。
     */
    private void collectMaintenanceDue(Map<String, WarningCandidate> candidateMap, LocalDateTime now) {
        List<CarOrderInfo> orderInfos = carOrderInfoMapper.selectList(new LambdaQueryWrapper<CarOrderInfo>()
            .select(CarOrderInfo::getOrderId, CarOrderInfo::getMaintenanceRemainingKm)
            .isNotNull(CarOrderInfo::getMaintenanceRemainingKm)
            .le(CarOrderInfo::getMaintenanceRemainingKm, 0));
        if (orderInfos.isEmpty()) {
            return;
        }
        Set<Long> orderIds = orderInfos.stream().map(CarOrderInfo::getOrderId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, CarOrder> orderMap = loadOrderMap(orderIds);
        Map<Long, DistUser> userMap = loadUserMap(orderMap.values().stream().map(CarOrder::getUserId).collect(Collectors.toSet()));
        Map<Long, DistUser> customerMap = loadUserMap(orderMap.values().stream().map(this::resolveCustomerUserId).collect(Collectors.toSet()));
        Map<Long, DistStore> storeMap = loadStoreMap(orderMap.values().stream().map(CarOrder::getStoreId).collect(Collectors.toSet()));
        for (CarOrderInfo info : orderInfos) {
            CarOrder order = orderMap.get(info.getOrderId());
            if (order == null) {
                continue;
            }
            DistUser user = userMap.get(order.getUserId());
            DistUser customer = customerMap.get(resolveCustomerUserId(order));
            DistStore store = storeMap.get(order.getStoreId());
            int exceededKm = Math.abs(info.getMaintenanceRemainingKm() == null ? 0 : info.getMaintenanceRemainingKm());
            candidateMap.put(buildWarningCode(WARNING_MAINTENANCE_DUE, "car_order_info", info.getOrderId()), new WarningCandidate()
                .setWarningCode(buildWarningCode(WARNING_MAINTENANCE_DUE, "car_order_info", info.getOrderId()))
                .setWarningType(WARNING_MAINTENANCE_DUE)
                .setWarningName("未保养客户")
                .setSeverity(exceededKm >= 500 ? SEVERITY_HIGH : SEVERITY_MEDIUM)
                .setBusinessType("car_order_info")
                .setBusinessId(info.getOrderId())
                .setBusinessNo(order.getOrderNo())
                .setRelatedOrderId(order.getId())
                .applySubjectStoreContext(order.getUserId(), user, order.getStoreId(), store)
                .setWarningTitle("客户保养已超提醒里程")
                .setWarningContent("客户" + resolveDisplayName(customer) + "尚未完成保养跟进，订单=" + safeValue(order.getOrderNo()) + "，联系电话=" + safeValue(customer == null ? null : customer.getPhone()))
                .setMetricValue("超出" + exceededKm + "km")
                .setOverdueDays(null));
        }
    }

    /**
     * 找出分销权益已经过期的账号，提醒运营跟进续期或状态处理。
     */
    private void collectExpiredBenefits(Map<String, WarningCandidate> candidateMap, LocalDateTime now) {
        List<DistUserRole> userRoles = distUserRoleMapper.selectList(new LambdaQueryWrapper<DistUserRole>()
            .select(DistUserRole::getUserId, DistUserRole::getDistributorExpireAt, DistUserRole::getDistributorStatus, DistUserRole::getIsDistributor)
            .eq(DistUserRole::getIsDistributor, Boolean.TRUE)
            .isNotNull(DistUserRole::getDistributorExpireAt)
            .lt(DistUserRole::getDistributorExpireAt, now));
        if (userRoles.isEmpty()) {
            return;
        }
        Map<Long, DistUser> userMap = loadUserMap(userRoles.stream().map(DistUserRole::getUserId).collect(Collectors.toSet()));
        Map<Long, DistStore> storeMap = loadStoreMap(userMap.values().stream().map(DistUser::getStoreId).collect(Collectors.toSet()));
        for (DistUserRole userRole : userRoles) {
            DistUser user = userMap.get(userRole.getUserId());
            if (user == null) {
                continue;
            }
            DistStore store = storeMap.get(user.getStoreId());
            int overdueDays = daysBetween(userRole.getDistributorExpireAt().toLocalDate(), now.toLocalDate());
            candidateMap.put(buildWarningCode(WARNING_BENEFIT_EXPIRED, "dist_user_role", userRole.getUserId()), new WarningCandidate()
                .setWarningCode(buildWarningCode(WARNING_BENEFIT_EXPIRED, "dist_user_role", userRole.getUserId()))
                .setWarningType(WARNING_BENEFIT_EXPIRED)
                .setWarningName("过期权益")
                .setSeverity(SEVERITY_HIGH)
                .setBusinessType("dist_user_role")
                .setBusinessId(userRole.getUserId())
                .setBusinessNo(user.getUsername())
                .applySubjectStoreContext(user.getId(), user, user.getStoreId(), store)
                .setWarningTitle("分销权益已过期")
                .setWarningContent("合作主体" + resolveDisplayName(user) + "的分销权益已过期，账号=" + safeValue(user.getUsername()))
                .setMetricValue(userRole.getDistributorExpireAt().format(DATE_TIME_FORMATTER))
                .setOverdueDays(overdueDays));
        }
    }

    /**
     * 找出长时间未转化为订单的待跟进推荐线索，生成线索超期类预警。
     */
    private void collectLeadFollowUpOverdue(Map<String, WarningCandidate> candidateMap, LocalDateTime now) {
        Date threshold = toDate(now.minusDays(LEAD_FOLLOW_UP_DAYS));
        List<DistReferralRecord> records = distReferralRecordMapper.selectList(new LambdaQueryWrapper<DistReferralRecord>()
            .select(DistReferralRecord::getId, DistReferralRecord::getBusinessNo, DistReferralRecord::getReferrerId,
                DistReferralRecord::getRefereeName, DistReferralRecord::getRefereePhone, DistReferralRecord::getOrderId,
                DistReferralRecord::getStatus, DistReferralRecord::getCreateTime)
            .eq(DistReferralRecord::getStatus, "pending")
            .isNull(DistReferralRecord::getOrderId)
            .le(DistReferralRecord::getCreateTime, threshold));
        if (records.isEmpty()) {
            return;
        }
        Map<Long, DistUser> userMap = loadUserMap(records.stream().map(DistReferralRecord::getReferrerId).collect(Collectors.toSet()));
        Map<Long, DistStore> storeMap = loadStoreMap(userMap.values().stream().map(DistUser::getStoreId).collect(Collectors.toSet()));
        for (DistReferralRecord record : records) {
            DistUser user = userMap.get(record.getReferrerId());
            DistStore store = user == null ? null : storeMap.get(user.getStoreId());
            int overdueDays = daysBetween(toLocalDateTime(record.getCreateTime()).toLocalDate(), now.toLocalDate()) - LEAD_FOLLOW_UP_DAYS;
            candidateMap.put(buildWarningCode(WARNING_LEAD_FOLLOW_UP_OVERDUE, "referral_record", record.getId()), new WarningCandidate()
                .setWarningCode(buildWarningCode(WARNING_LEAD_FOLLOW_UP_OVERDUE, "referral_record", record.getId()))
                .setWarningType(WARNING_LEAD_FOLLOW_UP_OVERDUE)
                .setWarningName("超期未跟进线索")
                .setSeverity(overdueDays >= 7 ? SEVERITY_HIGH : SEVERITY_MEDIUM)
                .setBusinessType("referral_record")
                .setBusinessId(record.getId())
                .setBusinessNo(record.getBusinessNo())
                .applySubjectStoreContext(record.getReferrerId(), user, user == null ? null : user.getStoreId(), store)
                .setWarningTitle("线索超期未跟进")
                .setWarningContent("推荐线索" + safeValue(record.getBusinessNo()) + "已超过" + LEAD_FOLLOW_UP_DAYS + "天未转订单，客户=" + safeValue(record.getRefereeName()) + "，联系电话=" + safeValue(record.getRefereePhone()))
                .setMetricValue("超期" + Math.max(overdueDays, 0) + "天")
                .setOverdueDays(Math.max(overdueDays, 0)));
        }
    }

    /**
     * 加载系统操作日志，并按统一的时间和关键字条件过滤后映射为通用追踪对象。
     */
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

    /**
     * 将订单流转日志转换成追踪记录，并通过预加载的订单和客户信息补足展示字段。
     */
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
        Map<Long, DistUser> customerMap = loadUserMap(orderMap.values().stream().map(this::resolveCustomerUserId).collect(Collectors.toSet()));
        List<DistOpsTraceVO> records = new ArrayList<>();
        for (CarOrderFlowLog log : logs) {
            CarOrder order = orderMap.get(log.getOrderId());
            if (!isUserAccessible(context.scopedUserIds, order == null ? null : order.getUserId())) {
                continue;
            }
            DistUser customer = customerMap.get(resolveCustomerUserId(order));
            String subjectName = customer != null ? resolveDisplayName(customer) : safeValue(order == null ? null : order.getOrderNo());
            if (!containsKeyword(context.keyword, order == null ? null : order.getOrderNo(), log.getOperatorName(), log.getStepDesc(), log.getRemark(), subjectName)) {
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

    /**
     * 根据收益明细生成佣金追踪记录，便于审计页面看到“谁因为什么拿到了多少钱”。
     */
    private List<DistOpsTraceVO> loadCommissionTraces(TraceQueryContext context) {
        LambdaQueryWrapper<DistReferralIncomeDetail> wrapper = new LambdaQueryWrapper<>();
        wrapper.ge(context.beginDate != null, DistReferralIncomeDetail::getCreateTime, context.beginDate);
        wrapper.le(context.endDate != null, DistReferralIncomeDetail::getCreateTime, context.endDate);
        wrapper.orderByDesc(DistReferralIncomeDetail::getCreateTime).orderByDesc(DistReferralIncomeDetail::getId);
        List<DistReferralIncomeDetail> incomes = distReferralIncomeDetailMapper.selectList(wrapper);
        if (incomes.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Long, DistUser> userMap = loadUserMap(incomes.stream().map(DistReferralIncomeDetail::getUserId).collect(Collectors.toSet()));
        Map<Long, DistReferralRecord> referralMap = loadReferralMap(incomes.stream().map(DistReferralIncomeDetail::getReferralRecordId).collect(Collectors.toSet()));
        List<DistOpsTraceVO> records = new ArrayList<>();
        for (DistReferralIncomeDetail income : incomes) {
            if (!isUserAccessible(context.scopedUserIds, income.getUserId())) {
                continue;
            }
            DistUser user = userMap.get(income.getUserId());
            DistReferralRecord referralRecord = referralMap.get(income.getReferralRecordId());
            if (!containsKeyword(context.keyword, income.getBusinessNo(), income.getIncomeType(), referralRecord == null ? null : referralRecord.getRefereeName(), resolveDisplayName(user))) {
                continue;
            }
            DistOpsTraceVO vo = new DistOpsTraceVO();
            vo.setTraceType(TRACE_COMMISSION);
            vo.setTraceTypeName("佣金流水");
            vo.setTraceId(String.valueOf(income.getId()));
            vo.setBusinessNo(income.getBusinessNo());
            vo.setTitle(resolveIncomeTypeName(income.getIncomeType()));
            vo.setContent("金额=" + centsToYuanText(income.getAmountCents()) + "，来源=" + safeValue(referralRecord == null ? null : referralRecord.getRefereeName()));
            vo.setOperatorName(safeValue(income.getSourceRole()));
            vo.setSubjectName(resolveDisplayName(user));
            vo.setStatus(safeValue(income.getIncomeStatus()));
            vo.setOccurredTime(toLocalDateTime(income.getCreateTime()));
            records.add(vo);
        }
        return records;
    }

    /**
     * 将消息通知日志转换成可读的追踪记录，并套用与预警一致的用户权限过滤。
     */
    private List<DistOpsTraceVO> loadMessageTraces(TraceQueryContext context) {
        LambdaQueryWrapper<DistMessageNotifyLog> wrapper = new LambdaQueryWrapper<>();
        wrapper.ge(context.beginDate != null, DistMessageNotifyLog::getCreateTime, context.beginDate);
        wrapper.le(context.endDate != null, DistMessageNotifyLog::getCreateTime, context.endDate);
        wrapper.orderByDesc(DistMessageNotifyLog::getCreateTime).orderByDesc(DistMessageNotifyLog::getId);
        applyScopedUserFilter(wrapper, DistMessageNotifyLog::getId, DistMessageNotifyLog::getReceiverUserId, context.scopedUserIds);
        List<DistMessageNotifyLog> logs = distMessageNotifyLogMapper.selectList(wrapper);
        List<DistOpsTraceVO> records = new ArrayList<>();
        for (DistMessageNotifyLog log : logs) {
            if (!containsKeyword(context.keyword, log.getSceneName(), log.getReceiverName(), log.getReceiverPhone(), log.getOutId())) {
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

    private List<DistOpsWarningRecord> listScopedWarnings() {
        LambdaQueryWrapper<DistOpsWarningRecord> wrapper = Wrappers.lambdaQuery();
        applyWarningScope(wrapper);
        return distOpsWarningRecordMapper.selectList(wrapper);
    }

    /**
     * 轨迹汇总与列表使用同一数据范围口径，避免非总部账号通过统计卡片获知其他组织的数据量。
     */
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
            .map(CarOrderFlowLog::getOrderId)
            .collect(Collectors.toSet()));
        return logs.stream()
            .map(log -> orderMap.get(log.getOrderId()))
            .filter(order -> isUserAccessible(context.scopedUserIds, order == null ? null : order.getUserId()))
            .count();
    }

    private long countCommissionTraces(TraceQueryContext context) {
        LambdaQueryWrapper<DistReferralIncomeDetail> wrapper = new LambdaQueryWrapper<>();
        wrapper.ge(context.beginDate != null, DistReferralIncomeDetail::getCreateTime, context.beginDate);
        wrapper.le(context.endDate != null, DistReferralIncomeDetail::getCreateTime, context.endDate);
        applyScopedUserFilter(wrapper, DistReferralIncomeDetail::getId, DistReferralIncomeDetail::getUserId, context.scopedUserIds);
        return distReferralIncomeDetailMapper.selectCount(wrapper);
    }

    private long countMessageTraces(TraceQueryContext context) {
        LambdaQueryWrapper<DistMessageNotifyLog> wrapper = new LambdaQueryWrapper<>();
        wrapper.ge(context.beginDate != null, DistMessageNotifyLog::getCreateTime, context.beginDate);
        wrapper.le(context.endDate != null, DistMessageNotifyLog::getCreateTime, context.endDate);
        applyScopedUserFilter(wrapper, DistMessageNotifyLog::getId, DistMessageNotifyLog::getReceiverUserId, context.scopedUserIds);
        return distMessageNotifyLogMapper.selectCount(wrapper);
    }

    private void applyWarningScope(LambdaQueryWrapper<DistOpsWarningRecord> wrapper) {
        applyScopedUserFilter(wrapper, DistOpsWarningRecord::getId, DistOpsWarningRecord::getSubjectUserId, loadScopedUserIdSet());
    }

    private void applyMessageScope(LambdaQueryWrapper<DistMessageNotifyLog> wrapper) {
        applyScopedUserFilter(wrapper, DistMessageNotifyLog::getId, DistMessageNotifyLog::getReceiverUserId, loadScopedUserIdSet());
    }

    /**
     * 将当前账号可见的用户范围收敛成一段通用 SQL 条件，方便不同表复用同一套权限过滤逻辑。
     */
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

    private Set<Long> loadScopedUserIdSet() {
        return loadScopedUserIdSet(distAccessScopeService.hasFullAccess());
    }

    private Set<Long> loadScopedUserIdSet(boolean fullAccess) {
        if (fullAccess) {
            return null;
        }
        List<Long> scopedUserIds = distAccessScopeService.resolveScopedUserIds(true);
        if (scopedUserIds == null) {
            return Collections.emptySet();
        }
        return new LinkedHashSet<>(scopedUserIds);
    }

    private boolean isUserAccessible(Set<Long> scopedUserIds, Long userId) {
        return scopedUserIds == null || (userId != null && scopedUserIds.contains(userId));
    }

    /**
     * 先把时间、关键字、权限范围等查询条件归一化，后续各类追踪加载逻辑只关心业务映射。
     */
    private TraceQueryContext buildTraceQueryContext(DistOpsTracePageDTO query) {
        LocalDateTime beginTime = parseBeginTime(query.getBeginTime());
        LocalDateTime endTime = parseEndTime(query.getEndTime());
        boolean fullAccess = distAccessScopeService.hasFullAccess();
        return new TraceQueryContext(
            beginTime,
            endTime,
            toDate(beginTime),
            toDate(endTime),
            query.getKeyword(),
            loadScopedUserIdSet(fullAccess),
            fullAccess
        );
    }

    private Map<Long, CarOrder> loadOrderMap(Collection<Long> orderIds) {
        Set<Long> validIds = normalizeIds(orderIds);
        if (validIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return carOrderMapper.selectBatchIds(validIds).stream()
            .collect(Collectors.toMap(CarOrder::getId, item -> item));
    }

    private Map<Long, CarOrderInfo> loadCarOrderInfoMap(Collection<Long> orderIds) {
        Set<Long> validIds = normalizeIds(orderIds);
        if (validIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return carOrderInfoMapper.selectBatchIds(validIds).stream()
            .collect(Collectors.toMap(CarOrderInfo::getOrderId, item -> item));
    }

    private Map<Long, DistUser> loadUserMap(Collection<Long> userIds) {
        Set<Long> validIds = normalizeIds(userIds);
        if (validIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return distUserMapper.selectBatchIds(validIds).stream()
            .collect(Collectors.toMap(DistUser::getId, item -> item));
    }

    /**
     * 客户身份以订单上的 customerUserId 为准；历史订单未写入时回退到 userId，兼容旧数据。
     */
    private Long resolveCustomerUserId(CarOrder order) {
        if (order == null) {
            return null;
        }
        return order.getCustomerUserId() != null ? order.getCustomerUserId() : order.getUserId();
    }

    private Map<Long, DistStore> loadStoreMap(Collection<Long> storeIds) {
        Set<Long> validIds = normalizeIds(storeIds);
        if (validIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return distStoreMapper.selectBatchIds(validIds).stream()
            .collect(Collectors.toMap(DistStore::getId, item -> item));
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
        return ids.stream().filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private long countByType(List<DistOpsWarningRecord> records, String warningType) {
        return records.stream()
            .filter(item -> STATUS_ACTIVE.equals(item.getWarningStatus()))
            .filter(item -> Objects.equals(warningType, item.getWarningType()))
            .count();
    }

    /**
     * 多个来源的追踪记录在内存中合并排序后，无法再直接走数据库分页，因此这里做内存分页。
     */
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

    private int defaultPageNum(Integer pageNum) {
        return pageNum == null || pageNum < 1 ? 1 : pageNum;
    }

    private int defaultPageSize(Integer pageSize) {
        return pageSize == null || pageSize < 1 ? 10 : Math.min(pageSize, 100);
    }

    private LocalDateTime parseBeginTime(String value) {
        return parseDateTime(value, false);
    }

    private LocalDateTime parseEndTime(String value) {
        return parseDateTime(value, true);
    }

    /**
     * 同时兼容“仅日期”和“完整时间戳”两种输入格式，方便接口统一处理时间过滤。
     */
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

    private String buildWarningCode(String warningType, String businessType, Long businessId) {
        return warningType + ":" + businessType + ":" + businessId;
    }

    private String resolveDisplayName(DistUser user) {
        if (user == null) {
            return "-";
        }
        if (StringUtils.isNotEmpty(user.getRealName())) {
            return user.getRealName().trim();
        }
        if (StringUtils.isNotEmpty(user.getUsername())) {
            return user.getUsername().trim();
        }
        return "ID:" + user.getId();
    }

    private String resolveStoreName(DistStore store) {
        return store == null ? "-" : safeValue(store.getStoreName());
    }

    private String buildRegionText(DistUser user) {
        if (user == null) {
            return "-";
        }
        List<String> regions = new ArrayList<>();
        if (StringUtils.isNotEmpty(user.getProvinceName())) {
            regions.add(user.getProvinceName().trim());
        }
        if (StringUtils.isNotEmpty(user.getCityName())) {
            regions.add(user.getCityName().trim());
        }
        if (StringUtils.isNotEmpty(user.getDistrictName())) {
            regions.add(user.getDistrictName().trim());
        }
        return regions.isEmpty() ? "-" : String.join("/", regions);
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

    /**
     * 把消息通知日志里的底层字段重新组织成面向业务人员可读的摘要文案。
     */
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

    /**
     * 把操作日志的请求方式、处理方法等元信息拼成一段简洁描述，方便时间线展示。
     */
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
        if (cents == null) {
            return "0.00元";
        }
        return BigDecimal.valueOf(cents)
            .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
            .toPlainString() + "元";
    }

    private int daysBetween(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) {
            return 0;
        }
        return (int) ChronoUnit.DAYS.between(startDate, endDate);
    }

    private LocalDateTime toLocalDateTime(Date date) {
        if (date == null) {
            return LocalDateTime.now();
        }
        return LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
    }

    private Date toDate(LocalDateTime time) {
        if (time == null) {
            return null;
        }
        return Date.from(time.atZone(ZoneId.systemDefault()).toInstant());
    }

    private String safeValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    /**
     * 追踪查询归一化后的上下文对象，供各类追踪加载逻辑复用。
     */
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

    /**
     * 预警扫描阶段使用的可变候选对象，所有预警规则最终都会先汇总成这种统一结构。
     */
    private final class WarningCandidate {
        private String warningCode;
        private String warningType;
        private String warningName;
        private String severity;
        private String businessType;
        private Long businessId;
        private String businessNo;
        private Long relatedOrderId;
        private Long subjectUserId;
        private String subjectName;
        private String subjectPhone;
        private Long storeId;
        private String storeName;
        private String regionText;
        private String warningTitle;
        private String warningContent;
        private String metricValue;
        private Integer overdueDays;

        private WarningCandidate setWarningCode(String warningCode) {
            this.warningCode = warningCode;
            return this;
        }

        private WarningCandidate setWarningType(String warningType) {
            this.warningType = warningType;
            return this;
        }

        private WarningCandidate setWarningName(String warningName) {
            this.warningName = warningName;
            return this;
        }

        private WarningCandidate setSeverity(String severity) {
            this.severity = severity;
            return this;
        }

        private WarningCandidate setBusinessType(String businessType) {
            this.businessType = businessType;
            return this;
        }

        private WarningCandidate setBusinessId(Long businessId) {
            this.businessId = businessId;
            return this;
        }

        private WarningCandidate setBusinessNo(String businessNo) {
            this.businessNo = businessNo;
            return this;
        }

        private WarningCandidate setRelatedOrderId(Long relatedOrderId) {
            this.relatedOrderId = relatedOrderId;
            return this;
        }

        private WarningCandidate setSubjectUserId(Long subjectUserId) {
            this.subjectUserId = subjectUserId;
            return this;
        }

        private WarningCandidate setSubjectName(String subjectName) {
            this.subjectName = subjectName;
            return this;
        }

        private WarningCandidate setSubjectPhone(String subjectPhone) {
            this.subjectPhone = subjectPhone;
            return this;
        }

        private WarningCandidate setStoreId(Long storeId) {
            this.storeId = storeId;
            return this;
        }

        private WarningCandidate setStoreName(String storeName) {
            this.storeName = storeName;
            return this;
        }

        private WarningCandidate setRegionText(String regionText) {
            this.regionText = regionText;
            return this;
        }

        private WarningCandidate applySubjectStoreContext(Long subjectUserId, DistUser user, Long storeId, DistStore store) {
            return setSubjectUserId(subjectUserId)
                .setSubjectName(resolveDisplayName(user))
                .setSubjectPhone(user == null ? null : user.getPhone())
                .setStoreId(storeId)
                .setStoreName(resolveStoreName(store))
                .setRegionText(buildRegionText(user));
        }

        private WarningCandidate setWarningTitle(String warningTitle) {
            this.warningTitle = warningTitle;
            return this;
        }

        private WarningCandidate setWarningContent(String warningContent) {
            this.warningContent = warningContent;
            return this;
        }

        private WarningCandidate setMetricValue(String metricValue) {
            this.metricValue = metricValue;
            return this;
        }

        private WarningCandidate setOverdueDays(Integer overdueDays) {
            this.overdueDays = overdueDays;
            return this;
        }
    }
}
