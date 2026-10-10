package com.ruoyi.server.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.server.config.MoneyGatewayProperties;
import com.ruoyi.server.entity.domain.MoneyCallbackEvent;
import com.ruoyi.server.mapper.MoneyCallbackEventMapper;
import com.ruoyi.server.service.MoneyCallbackProcessingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.time.LocalDateTime;

/** 有界扫描可靠事件，包括过期租约；独立于新交易开关。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MoneyCallbackProcessingTask {
    private final MoneyGatewayProperties properties;
    private final MoneyCallbackEventMapper events;
    private final MoneyCallbackProcessingService processing;

    @Scheduled(fixedDelayString = "${app.money.callback-delay-ms:5000}")
    public void process() {
        if (!properties.isCallbackEnabled()) return;
        LocalDateTime now = LocalDateTime.now();
        var ready = events.selectList(new LambdaQueryWrapper<MoneyCallbackEvent>()
            .in(MoneyCallbackEvent::getProcessStatus, "PENDING", "RETRY", "PROCESSING")
            .le(MoneyCallbackEvent::getNextAttemptAt, now)
            .and(w -> w.isNull(MoneyCallbackEvent::getLeaseUntil).or().le(MoneyCallbackEvent::getLeaseUntil, now))
            .orderByAsc(MoneyCallbackEvent::getNextAttemptAt).orderByAsc(MoneyCallbackEvent::getId).last("LIMIT 20"));
        for (MoneyCallbackEvent event : ready) {
            try { processing.process(event.getId()); }
            catch (RuntimeException failure) { log.warn("资金通知消费待恢复: eventId={}", event.getId()); }
        }
    }
}
