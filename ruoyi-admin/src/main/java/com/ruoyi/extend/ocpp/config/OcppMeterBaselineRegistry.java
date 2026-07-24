package com.ruoyi.extend.ocpp.config;

import com.ruoyi.common.exception.ServiceException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 将桩的绝对电表读数转换为当前业务订单的已充电量。
 *
 * <p>OCPP 的 Energy.Active.Import.Register 通常是设备累计读数，不能直接写入订单，
 * 否则会把历史充电量再次计费。此处按订单保存起始读数；应用重启后可根据最近一条订单
 * 快照反推基线，使后续上报继续得到本订单累计电量。</p>
 */
@Component
public class OcppMeterBaselineRegistry {

    private final Map<Long, BigDecimal> meterStartByOrderId = new ConcurrentHashMap<>();

    public void rememberStart(Long orderId, BigDecimal meterStartKwh) {
        meterStartByOrderId.put(orderId, meterStartKwh);
    }

    public BigDecimal resolveConsumption(Long orderId, BigDecimal absoluteMeterKwh,
                                         BigDecimal latestOrderConsumptionKwh) {
        BigDecimal meterStart = meterStartByOrderId.computeIfAbsent(orderId, ignored -> {
            if (latestOrderConsumptionKwh == null) {
                return absoluteMeterKwh;
            }
            return absoluteMeterKwh.subtract(latestOrderConsumptionKwh);
        });
        BigDecimal consumption = absoluteMeterKwh.subtract(meterStart);
        if (consumption.signum() < 0) {
            throw new ServiceException("充电桩电表读数小于本订单起始读数，拒绝写入计费快照");
        }
        return consumption;
    }

    public void forget(Long orderId) {
        meterStartByOrderId.remove(orderId);
    }
}
