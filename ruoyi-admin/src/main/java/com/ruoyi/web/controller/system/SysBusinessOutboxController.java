package com.ruoyi.web.controller.system;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.BusinessOutbox;
import com.ruoyi.backend.mq.BusinessEventConsumeLog;
import com.ruoyi.backend.mq.BusinessEventConsumeLogService;
import com.ruoyi.backend.mq.BusinessEventMalformedMessageService;
import com.ruoyi.backend.mq.BusinessEventRetryRequestService;
import com.ruoyi.backend.service.BusinessOutboxService;
import com.ruoyi.common.core.domain.AjaxResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 业务事件死信的人工处置入口。
 *
 * <p>死信表示自动重试已达到上限，继续重试前必须由具备系统级权限的人员核对业务事实。
 * 该控制器不允许修改事件正文、幂等键或聚合顺序，只能重投既有不可变事件。</p>
 */
@RestController
@RequestMapping("/system/business-outbox")
@RequiredArgsConstructor
public class SysBusinessOutboxController {
    private static final int AGGREGATE_RETRY_LIMIT = 500;

    private final BusinessOutboxService businessOutboxService;
    private final BusinessEventConsumeLogService consumeLogService;
    private final BusinessEventRetryRequestService retryRequestService;
    private final BusinessEventMalformedMessageService malformedMessageService;

    @GetMapping("/dead-letters")
    @PreAuthorize("@ss.hasPermi('system:businessOutbox:list')")
    public AjaxResult pageDeadLetters(@RequestParam(defaultValue = "1") Integer pageNum,
                                      @RequestParam(defaultValue = "20") Integer pageSize) {
        IPage<BusinessOutbox> page = businessOutboxService.pageDeadLetters(pageNum, pageSize);
        return AjaxResult.success(page);
    }

    @PutMapping("/dead-letters/{id}/retry")
    @PreAuthorize("@ss.hasPermi('system:businessOutbox:retry')")
    public AjaxResult retryDeadLetter(@PathVariable Long id) {
        BusinessOutbox outbox = businessOutboxService.getById(id);
        if (!retryRequestService.requestOutboxPublishRetry(outbox, com.ruoyi.common.utils.SecurityUtils.getUsername())) {
            return AjaxResult.error("死信不存在或已被其他操作处理");
        }
        return AjaxResult.success("已创建发布重试请求，等待可靠投递");
    }

    /** 查询消费者最终死信，不修改 RabbitMQ 或数据库状态。 */
    @GetMapping("/consume-dead-letters")
    @PreAuthorize("@ss.hasPermi('system:businessOutbox:consumeList')")
    public AjaxResult pageConsumeDeadLetters(@RequestParam(defaultValue = "1") Integer pageNum,
                                             @RequestParam(defaultValue = "20") Integer pageSize) {
        return AjaxResult.success(consumeLogService.pageDeadLetters(pageNum, pageSize));
    }

    @GetMapping("/malformed-messages")
    @PreAuthorize("@ss.hasPermi('system:businessOutbox:consumeList')")
    public AjaxResult pageMalformedMessages(@RequestParam(defaultValue = "1") Integer pageNum,
                                             @RequestParam(defaultValue = "20") Integer pageSize) {
        return AjaxResult.success(malformedMessageService.page(pageNum, pageSize));
    }

    /** 按事件查看各责任域消费者处理状态。 */
    @GetMapping("/events/{eventId}/consumers")
    @PreAuthorize("@ss.hasPermi('system:businessOutbox:consumeList')")
    public AjaxResult pageConsumerStatuses(@PathVariable String eventId,
                                            @RequestParam(defaultValue = "1") Integer pageNum,
                                            @RequestParam(defaultValue = "20") Integer pageSize) {
        return AjaxResult.success(consumeLogService.pageByEventId(eventId, pageNum, pageSize));
    }

    /**
     * 聚合展示一条不可变业务事件的发布、责任域消费和顺序阻塞状态。
     * 查询只读取台账，不会触发重试或改变原始事件正文。
     */
    @GetMapping("/events/{eventId}/status")
    @PreAuthorize("@ss.hasPermi('system:businessOutbox:consumeList')")
    public AjaxResult eventStatus(@PathVariable String eventId) {
        BusinessOutbox outbox = businessOutboxService.getByEventId(eventId);
        if (outbox == null) {
            return AjaxResult.error("原始业务事件不存在");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("outbox", outbox);
        result.put("consumers", consumeLogService.pageByEventId(eventId, 1, 100).getRecords());
        Map<String, Boolean> blocked = new LinkedHashMap<>();
        for (String consumerName : com.ruoyi.backend.mq.BusinessEventRouting.consumerNames()) {
            blocked.put(consumerName, consumeLogService.hasUnresolvedAggregatePredecessor(outbox, consumerName));
        }
        result.put("aggregateBlocked", blocked);
        return AjaxResult.success(result);
    }

    /**
     * 只复位指定消费者的死信，并定向投递到该消费者的主队列。
     * 已成功的其他责任域绝不会收到这次人工重试，避免把单个消费者的问题变成全量广播。
     */
    @PutMapping("/consume-dead-letters/{id}/retry")
    @PreAuthorize("@ss.hasPermi('system:businessOutbox:consumeRetry')")
    public AjaxResult retryConsumeDeadLetter(@PathVariable Long id) {
        BusinessEventConsumeLog consumeLog = consumeLogService.getByIdOrNull(id);
        if (!retryRequestService.request(consumeLog, com.ruoyi.common.utils.SecurityUtils.getUsername())) {
            return AjaxResult.error("消费者死信不存在、已在重试或原始事件无效");
        }
        return AjaxResult.success("已创建重试请求，等待可靠投递");
    }

    /**
     * 将同一聚合的消费者死信按 aggregateSequence 从小到大重投。
     * 一旦前序事件无法重新发布立即停止，避免人为跨越顺序约束生成不完整财务或收益结果。
     */
    @PutMapping("/aggregates/{aggregateType}/{aggregateId}/consume-dead-letters/retry")
    @PreAuthorize("@ss.hasPermi('system:businessOutbox:consumeRetry')")
    public AjaxResult retryAggregateConsumerDeadLetters(@PathVariable String aggregateType, @PathVariable Long aggregateId) {
        List<BusinessOutbox> events = businessOutboxService.listByAggregate(aggregateType, aggregateId, AGGREGATE_RETRY_LIMIT);
        int retried = 0;
        for (BusinessOutbox event : events) {
            for (BusinessEventConsumeLog consumeLog : consumeLogService.listDeadLettersByEventId(event.getEventId())) {
                if (!retryRequestService.request(consumeLog, com.ruoyi.common.utils.SecurityUtils.getUsername())) {
                    return AjaxResult.error("聚合事件重试在 eventId=" + event.getEventId() + " 处停止：死信不存在、已在重试或原始事件无效");
                }
                retried++;
            }
        }
        return AjaxResult.success("已按原始聚合顺序创建 " + retried + " 个可靠重试请求");
    }
}
