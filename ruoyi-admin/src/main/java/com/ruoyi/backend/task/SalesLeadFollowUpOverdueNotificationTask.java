package com.ruoyi.backend.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistSalesLead;
import com.ruoyi.backend.entity.domain.DistSalesLeadPlan;
import com.ruoyi.backend.enums.SalesLeadPlanStatus;
import com.ruoyi.backend.mapper.DistSalesLeadMapper;
import com.ruoyi.backend.mapper.DistSalesLeadPlanMapper;
import com.ruoyi.backend.service.SalesLeadService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Converts overdue follow-up plans into one-time notification events. The plan remains pending so sales staff can
 * still execute it; notification state is tracked independently by the message outbox idempotency key.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SalesLeadFollowUpOverdueNotificationTask {

    private static final int MAX_BATCH_SIZE = 500;

    private final DistSalesLeadPlanMapper planMapper;
    private final DistSalesLeadMapper leadMapper;
    private final SalesLeadService salesLeadService;

    @Scheduled(cron = "${dist.sales-lead.follow-up-overdue.cron:0 10 9 * * ?}",
        zone = "${dist.sales-lead.follow-up-overdue.time-zone:Asia/Shanghai}")
    public void notifyOverduePlans() {
        try {
            List<DistSalesLeadPlan> overduePlans = planMapper.selectList(new LambdaQueryWrapper<DistSalesLeadPlan>()
                .eq(DistSalesLeadPlan::getPlanStatus, SalesLeadPlanStatus.PENDING)
                .lt(DistSalesLeadPlan::getPlannedAt, LocalDateTime.now())
                .orderByAsc(DistSalesLeadPlan::getPlannedAt)
                .last("LIMIT " + MAX_BATCH_SIZE));
            if (overduePlans.isEmpty()) {
                return;
            }
            Map<Long, DistSalesLead> leads = leadMapper.selectBatchIds(overduePlans.stream()
                    .map(DistSalesLeadPlan::getLeadId).distinct().collect(Collectors.toList()))
                .stream().collect(Collectors.toMap(DistSalesLead::getId, lead -> lead));
            for (DistSalesLeadPlan plan : overduePlans) {
                salesLeadService.appendFollowUpOverdueNotification(leads.get(plan.getLeadId()), plan.getId());
            }
        } catch (Exception exception) {
            log.error("Failed to create overdue sales lead follow-up notifications", exception);
        }
    }
}
