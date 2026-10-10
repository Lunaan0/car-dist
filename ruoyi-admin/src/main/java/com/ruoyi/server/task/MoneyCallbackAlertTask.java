package com.ruoyi.server.task;

import com.ruoyi.server.config.MoneyGatewayProperties;
import com.ruoyi.server.service.MoneyCallbackOperationsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.util.concurrent.atomic.AtomicReference;

/** 接入现有日志告警采集；同一进程节流，不能输出报文或租约。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MoneyCallbackAlertTask {
    private final MoneyGatewayProperties properties;
    private final MoneyCallbackOperationsService operations;
    private final AtomicReference<Long> lastWarning = new AtomicReference<>();
    @Scheduled(fixedDelayString="${app.money.callback-alert-delay-ms:60000}")
    public void monitor() {
        if(!properties.isCallbackEnabled() || !properties.isCallbackAlertEnabled()) return;
        try {
            var summary=operations.summary();
            if(!needsAttention(summary)) return;
            if(allowWarning()) log.warn("MONEY_CALLBACK_ATTENTION unresolved={}, expiredLeases={}, overdue={}, rejectedRecent={}",
                summary.unresolved(),summary.expiredLeases(),summary.overdue(),summary.rejectedRecent());
        } catch(RuntimeException failure) {
            if(allowWarning()) log.warn("MONEY_CALLBACK_MONITOR_UNAVAILABLE");
        }
    }
    public static boolean needsAttention(MoneyCallbackOperationsService.Summary s) {
        return s!=null && s.enabled() && (positive(s.expiredLeases()) || positive(s.overdue()) || (s.rejectedRecent()!=null && s.rejectedRecent()>=20));
    }
    private static boolean positive(Long value) {return value!=null && value>0;}
    private boolean allowWarning() {
        long now=System.nanoTime(); Long last=lastWarning.get();
        long interval=Math.max(60000,Math.min(3600000,properties.getCallbackAlertLogIntervalMs()))*1000000;
        return (last==null || now-last>=interval) && lastWarning.compareAndSet(last,now);
    }
}
