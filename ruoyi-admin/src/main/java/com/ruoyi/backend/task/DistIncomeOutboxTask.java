package com.ruoyi.backend.task;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.BusinessOutbox;
import com.ruoyi.backend.service.BusinessOutboxService;
import com.ruoyi.backend.service.IDistFinanceCenterService;
import com.ruoyi.backend.service.InsuranceRenewalNotificationService;
import com.ruoyi.backend.service.OrderDepartmentTaskService;
import com.ruoyi.backend.service.ReferralRewardOrchestrationService;
import com.ruoyi.backend.service.ReferralIncomeProjectionService;
import com.ruoyi.backend.service.SalesmanBusinessNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 近实时消费收益相关业务事件。
 *
 * <p>当前消费者复用幂等台账同步器；后续可按事件类型拆成更细的消费者而不改变生产端。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DistIncomeOutboxTask {

    private final BusinessOutboxService outboxService;
    private final IDistFinanceCenterService financeCenterService;
    private final OrderDepartmentTaskService orderDepartmentTaskService;
    private final ReferralRewardOrchestrationService referralRewardOrchestrationService;
    private final ReferralIncomeProjectionService referralIncomeProjectionService;
    private final InsuranceRenewalNotificationService insuranceRenewalNotificationService;
    private final SalesmanBusinessNotificationService salesmanBusinessNotificationService;
    private final ObjectMapper objectMapper;

    @Scheduled(fixedDelayString = "${dist.finance.outbox.fixed-delay-ms:3000}")
    public void consumeIncomeEvents() {
        List<BusinessOutbox> events = outboxService.listPending(100);
        for (BusinessOutbox event : events) {
            // 多实例可能读取到同一批候选事件；只有取得租约的实例可以执行后续业务副作用。
            if (!outboxService.tryClaim(event.getId())) {
                continue;
            }
            try {
                if (SalesmanBusinessNotificationService.EVENT_COMMISSION_SETTLEMENT_CONFIRMED.equals(event.getEventType())
                    || SalesmanBusinessNotificationService.EVENT_COMMISSION_SETTLEMENT_PAID.equals(event.getEventType())) {
                    dispatchCommissionSettlementNotification(event);
                } else if (InsuranceRenewalNotificationService.EVENT_TYPE_INSURANCE_RENEWAL_DUE.equals(event.getEventType())) {
                    insuranceRenewalNotificationService.dispatchDueNotification(event);
                } else {
                    orderDepartmentTaskService.onBusinessEvent(event);
                    referralRewardOrchestrationService.onBusinessEvent(event);
                    financeCenterService.syncBusinessLedgers();
                    referralIncomeProjectionService.rebuildAffected(event);
                }
                // markPublished 使用 CAS(status=PENDING) 兜底并发重复消费；检查返回值以便发现租约过期后的重复处理。
                if (!outboxService.markPublished(event.getId())) {
                    log.warn("收益事件已被其他实例处理或状态异常，eventId={}", event.getEventId());
                }
            } catch (Exception exception) {
                outboxService.markRetry(event.getId(), exception.getMessage());
                log.error("收益事件消费失败，eventId={}", event.getEventId(), exception);
                // 同一聚合按 sequence 消费；前序失败后跳过本聚合后续事件，但继续处理其他聚合，
                // 避免一个高频失败聚合"饿死"其他聚合的事件处理。同一聚合的顺序由 listPending 的 notExists 子查询保证。
                continue;
            }
        }
    }

    private void dispatchCommissionSettlementNotification(BusinessOutbox event) throws Exception {
        JsonNode payload = objectMapper.readTree(event.getPayloadJson());
        long settlementId = payload.path("settlementId").asLong(0L);
        long beneficiaryUserId = payload.path("beneficiaryUserId").asLong(0L);
        if (settlementId <= 0L || beneficiaryUserId <= 0L) {
            throw new IllegalArgumentException("佣金结算通知缺少结算单或接收人");
        }
        salesmanBusinessNotificationService.notifyCommissionSettlementEvent(
            event.getEventType(),
            settlementId,
            beneficiaryUserId,
            payload.path("settlementNo").asText("-"),
            payload.path("amountCents").asLong(0L)
        );
    }
}
