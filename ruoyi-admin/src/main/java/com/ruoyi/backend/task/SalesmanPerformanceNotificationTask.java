package com.ruoyi.backend.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.SalesmanBusinessDataQueryDTO;
import com.ruoyi.backend.entity.vo.SalesmanBusinessDataVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.backend.service.SalesmanBusinessDataService;
import com.ruoyi.backend.service.BusinessOutboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** 每日汇总前一日已冻结业务台账，并向有成交数据的有效业务员发送业绩通知。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SalesmanPerformanceNotificationTask {

    private static final DateTimeFormatter PERIOD_FORMATTER = DateTimeFormatter.ofPattern("yyyy年MM月dd日");

    private final IDistUserService distUserService;
    private final SalesmanBusinessDataService salesmanBusinessDataService;
    private final BusinessOutboxService outboxService;

    @Scheduled(cron = "${dist.notification.performance.cron:0 5 8 * * ?}")
    public void sendPreviousDayPerformance() {
        LocalDate statisticDate = LocalDate.now().minusDays(1);
        List<DistUser> salesmen = distUserService.list(new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getRoleType, DistUserRoleType.SALESMAN)
            .eq(DistUser::getStatus, false)
            .and(wrapper -> wrapper.isNull(DistUser::getJobStatus)
                .or().eq(DistUser::getJobStatus, "")
                .or().eq(DistUser::getJobStatus, "active")));

        for (DistUser salesman : salesmen) {
            try {
                SalesmanBusinessDataQueryDTO query = new SalesmanBusinessDataQueryDTO();
                query.setStartDate(statisticDate);
                query.setEndDate(statisticDate);
                SalesmanBusinessDataVO data = salesmanBusinessDataService.getBusinessData(salesman.getId(), query);
                long orderCount = data.getTransactionOrderCount() == null ? 0L : data.getTransactionOrderCount();
                if (orderCount <= 0) {
                    continue;
                }
                String period = statisticDate.format(PERIOD_FORMATTER);
                outboxService.append("salesman_performance", salesman.getId(), "SALESMAN_PERFORMANCE_NOTIFICATION",
                    "SALESMAN_PERFORMANCE_NOTIFICATION:" + statisticDate + ":" + salesman.getId(),
                    java.util.Map.of("salesmanId", salesman.getId(), "period", period,
                        "amountCents", data.getTransactionAmountCents() == null ? 0L : data.getTransactionAmountCents()));
            } catch (Exception exception) {
                // 单个账号数据异常不能阻断其他业务员的每日业绩通知。
                log.error("发送业务员每日业绩通知失败，salesmanId={}, statisticDate={}",
                    salesman.getId(), statisticDate, exception);
            }
        }
    }
}
