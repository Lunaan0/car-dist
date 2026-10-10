package com.ruoyi.server.task;

import com.ruoyi.server.config.MoneyGatewayProperties;
import com.ruoyi.server.service.MoneyReconcileMonitorService;
import com.ruoyi.server.service.MoneyReconcileMonitorService.Area;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.util.concurrent.atomic.AtomicReferenceArray;

/** 接入现有固定日志告警，按责任域节流；数据库不可用与资金积压分别报告。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MoneyReconcileAlertTask {
    private final MoneyGatewayProperties properties;
    private final MoneyReconcileMonitorService monitor;
    private final AtomicReferenceArray<Long> lastWarning=new AtomicReferenceArray<>(Area.values().length*2);
    @Scheduled(fixedDelayString="${app.money.reconcile-alert-delay-ms:60000}")
    public void monitor() {
        if(!properties.isReconcileAlertEnabled()) return;
        for(var area:Area.values()) {
            if(!(area==Area.PAYOUT?properties.isPayoutReconcileEnabled():properties.isPaymentReconcileEnabled())) continue;
            try {
                var stats=monitor.collect(area);
                if(stats.needsAttention() && allowWarning(area,false))
                    log.warn("MONEY_RECONCILE_ATTENTION area={}, pending={}, overdue={}, staleQueries={}, unsettled={}, failed={}, expiredLeases={}",
                        area,stats.pending(),stats.overdue(),stats.staleQueries(),stats.unsettled(),stats.failed(),stats.expiredLeases());
            } catch(RuntimeException failure) {
                // 不打印异常原文或SQL；一次监控失败不能伪装成零积压，也不影响另外两个责任域。
                if(allowWarning(area,true)) log.warn("MONEY_RECONCILE_MONITOR_UNAVAILABLE area={}",area);
            }
        }
    }
    private boolean allowWarning(Area area,boolean unavailable) {
        int slot=area.ordinal()*2+(unavailable?1:0);long now=System.nanoTime();Long last=lastWarning.get(slot);
        long interval=Math.max(60000,Math.min(3600000,properties.getReconcileAlertLogIntervalMs()))*1000000;
        return (last==null || now-last>=interval) && lastWarning.compareAndSet(slot,last,now);
    }
}
