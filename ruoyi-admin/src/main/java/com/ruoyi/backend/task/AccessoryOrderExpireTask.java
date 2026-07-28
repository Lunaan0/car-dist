package com.ruoyi.backend.task;

import com.ruoyi.backend.service.AppMallService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 每分钟清理一次超过支付时限的配件待付款订单。 */
@Component
@RequiredArgsConstructor
public class AccessoryOrderExpireTask {
    private final AppMallService appMallService;

    @Scheduled(cron = "0 */1 * * * ?")
    public void expirePendingAccessoryOrders() {
        appMallService.expirePendingOrders();
    }
}
