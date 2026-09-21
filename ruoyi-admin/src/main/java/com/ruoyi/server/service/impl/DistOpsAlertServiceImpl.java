package com.ruoyi.server.service.impl;

import com.ruoyi.server.support.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.DistOpsWarningRecord;
import com.ruoyi.server.entity.dto.DistOpsTracePageDTO;
import com.ruoyi.server.entity.dto.DistOpsWarningPageDTO;
import com.ruoyi.server.entity.vo.DistOpsTraceVO;
import com.ruoyi.server.entity.vo.DistOpsWarningSummaryVO;
import com.ruoyi.server.entity.vo.DistOpsWarningVO;
import com.ruoyi.server.mapper.DistOpsWarningRecordMapper;
import com.ruoyi.server.service.DistAccessScopeService;
import com.ruoyi.server.service.IDistOpsAlertService;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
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

    private static final String WARNING_STAGNANT_ORDER = "stagnant_order";
    private static final String WARNING_OVERDUE_REPAYMENT = "overdue_repayment";
    private static final String WARNING_INSURANCE_EXPIRED = "insurance_expired";
    private static final String WARNING_MAINTENANCE_DUE = "maintenance_due";
    private static final String WARNING_BENEFIT_EXPIRED = "benefit_expired";
    private static final String WARNING_LEAD_FOLLOW_UP_OVERDUE = "lead_follow_up_overdue";
    private static final String WARNING_AGENT_SLA_PREFIX = "agent_sla_";

    private final DistOpsWarningRecordMapper distOpsWarningRecordMapper;
    private final OpsWarningScanner opsWarningScanner;
    private final OpsTraceAggregator opsTraceAggregator;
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
        OpsTraceAggregator.TraceCounts traceCounts = opsTraceAggregator.countTraces();
        summary.setOperationTraceCount(traceCounts.operation());
        summary.setOrderChangeTraceCount(traceCounts.orderChange());
        summary.setCommissionTraceCount(traceCounts.commission());
        summary.setMessageTraceCount(traceCounts.message());
        summary.setLastScanTime(lastScanTime);
        return summary;
    }

    /**
     * 查询最近一次扫描落库的预警快照。需要立即重算时，应调用受单独权限保护的刷新接口。
     */
    @Override
    public IPage<DistOpsWarningVO> listWarningPage(DistOpsWarningPageDTO query) {
        DistOpsWarningPageDTO safeQuery = query == null ? new DistOpsWarningPageDTO() : query;
        Page<DistOpsWarningRecord> page = new Page<>(PageUtils.normalizePageNum(safeQuery.getPageNum()),
            PageUtils.normalizePageSize(safeQuery.getPageSize(), 10, 100));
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
        return distOpsWarningRecordMapper.selectPage(page, wrapper).convert(item -> {
            DistOpsWarningVO vo = new DistOpsWarningVO();
            BeanUtils.copyProperties(item, vo);
            return vo;
        });
    }

    /**
     * 把操作日志、订单变更、佣金流水、消息发送等多种来源的追踪记录合并成一条时间线，
     * 供前端统一分页展示。
     */
    @Override
    public IPage<DistOpsTraceVO> listTracePage(DistOpsTracePageDTO query) {
        return opsTraceAggregator.listTracePage(query);
    }

    /**
     * 从业务源表重新计算所有衍生预警，再把仍然命中的预警更新为激活状态，
     * 同时将已经不再命中的历史预警标记为已解决。
     */
    @Override
    public synchronized void refreshWarnings() {
        LocalDateTime now = LocalDateTime.now();
        Map<String, OpsWarningCandidate> candidateMap = opsWarningScanner.scan(now);

        List<DistOpsWarningRecord> existingRecords = distOpsWarningRecordMapper.selectList(
            Wrappers.<DistOpsWarningRecord>lambdaQuery()
                // 代理 SLA 预警按业务类型动态生成 warningType，必须按前缀查询；否则下一轮扫描
                // 无法命中已落库记录，会重复插入同一个 warningCode 并触发唯一索引冲突。
                .and(query -> query
                    .in(DistOpsWarningRecord::getWarningType, List.of(
                        WARNING_STAGNANT_ORDER,
                        WARNING_OVERDUE_REPAYMENT,
                        WARNING_INSURANCE_EXPIRED,
                        WARNING_MAINTENANCE_DUE,
                        WARNING_BENEFIT_EXPIRED,
                        WARNING_LEAD_FOLLOW_UP_OVERDUE
                    ))
                    .or()
                    .likeRight(DistOpsWarningRecord::getWarningType, WARNING_AGENT_SLA_PREFIX))
        );
        Map<String, DistOpsWarningRecord> existingMap = existingRecords.stream()
            .collect(Collectors.toMap(DistOpsWarningRecord::getWarningCode, item -> item, (left, right) -> left, LinkedHashMap::new));

        // 候选预警命中：新增则插入，已存在则覆盖最新检测结果。
        for (OpsWarningCandidate candidate : candidateMap.values()) {
            DistOpsWarningRecord record = existingMap.remove(candidate.warningCode);
            if (record == null) {
                record = new DistOpsWarningRecord();
                record.setWarningCode(candidate.warningCode);
                record.setFirstDetectedTime(now);
                record.setCreateBy("system");
                fillWarningRecord(record, candidate, now);
                insertOrUpdateConcurrentWarning(record, candidate, now);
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
     * 同一应用实例由 {@link #refreshWarnings()} 的 synchronized 保证串行执行，但多节点部署时仍可能
     * 在“查询不存在”和“插入记录”之间发生竞争。warning_code 是最终幂等键，遇到重复键后回查并更新
     * 已由其他节点写入的记录，避免一次正常竞争中断整轮预警刷新。
     */
    private void insertOrUpdateConcurrentWarning(DistOpsWarningRecord newRecord,
                                                 OpsWarningCandidate candidate,
                                                 LocalDateTime now) {
        try {
            distOpsWarningRecordMapper.insert(newRecord);
        } catch (DuplicateKeyException ex) {
            DistOpsWarningRecord concurrentRecord = distOpsWarningRecordMapper.selectOne(
                Wrappers.<DistOpsWarningRecord>lambdaQuery()
                    .eq(DistOpsWarningRecord::getWarningCode, candidate.warningCode)
                    .last("LIMIT 1")
            );
            if (concurrentRecord == null) {
                throw ex;
            }
            fillWarningRecord(concurrentRecord, candidate, now);
            distOpsWarningRecordMapper.updateById(concurrentRecord);
        }
    }

    /**
     * 将内存里的预警候选对象映射成数据库实体字段，保证新增和更新走的是同一套赋值规则。
     */
    private void fillWarningRecord(DistOpsWarningRecord record, OpsWarningCandidate candidate, LocalDateTime now) {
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

    private List<DistOpsWarningRecord> listScopedWarnings() {
        LambdaQueryWrapper<DistOpsWarningRecord> wrapper = Wrappers.lambdaQuery();
        applyWarningScope(wrapper);
        return distOpsWarningRecordMapper.selectList(wrapper);
    }

    private void applyWarningScope(LambdaQueryWrapper<DistOpsWarningRecord> wrapper) {
        applyScopedUserFilter(wrapper, DistOpsWarningRecord::getId, DistOpsWarningRecord::getSubjectUserId, loadScopedUserIdSet());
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

    private long countByType(List<DistOpsWarningRecord> records, String warningType) {
        return records.stream()
            .filter(item -> STATUS_ACTIVE.equals(item.getWarningStatus()))
            .filter(item -> Objects.equals(warningType, item.getWarningType()))
            .count();
    }

}
