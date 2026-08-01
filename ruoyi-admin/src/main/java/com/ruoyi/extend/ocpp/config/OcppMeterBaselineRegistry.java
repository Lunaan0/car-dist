package com.ruoyi.extend.ocpp.config;

import com.ruoyi.common.exception.ServiceException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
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
    private final Set<Long> activeTransactionOrderIds = ConcurrentHashMap.newKeySet();
    private final Set<Long> disconnectedTransactionOrderIds = ConcurrentHashMap.newKeySet();

    /**
     * 记录一段设备交易的电表起点。
     *
     * <p>同一连接内使用新 uniqueId 重复发送 StartTransaction 时不能覆盖原基线，否则会把已经累计的
     * 电量重复计算；连接确实断开后重新开始一段 SEM 会话时，则以“新电表起点减去订单已累计电量”
     * 作为新基线，使模拟器从 0Wh 重启后仍能从原订单电量继续累加。</p>
     */
    public synchronized void rememberStart(Long orderId, BigDecimal meterStartKwh,
                                           BigDecimal latestOrderConsumptionKwh) {
        if (activeTransactionOrderIds.contains(orderId)
            && !disconnectedTransactionOrderIds.contains(orderId)
            && meterStartByOrderId.containsKey(orderId)) {
            return;
        }
        BigDecimal carriedConsumption = latestOrderConsumptionKwh == null
            ? BigDecimal.ZERO : latestOrderConsumptionKwh;
        meterStartByOrderId.put(orderId, meterStartKwh.subtract(carriedConsumption));
        activeTransactionOrderIds.add(orderId);
        disconnectedTransactionOrderIds.remove(orderId);
    }

    public synchronized BigDecimal resolveConsumption(Long orderId, BigDecimal absoluteMeterKwh,
                                                      BigDecimal latestOrderConsumptionKwh) {
        BigDecimal meterStart = meterStartByOrderId.computeIfAbsent(orderId, ignored -> {
            if (latestOrderConsumptionKwh == null) {
                return absoluteMeterKwh;
            }
            return absoluteMeterKwh.subtract(latestOrderConsumptionKwh);
        });
        // 后端重启后注册表为空；收到携带 transactionId 的 MeterValues 本身即可证明设备交易仍然活跃。
        activeTransactionOrderIds.add(orderId);
        disconnectedTransactionOrderIds.remove(orderId);
        BigDecimal consumption = absoluteMeterKwh.subtract(meterStart);
        if (consumption.signum() < 0) {
            throw new ServiceException("充电桩电表读数小于本订单起始读数，拒绝写入计费快照");
        }
        return consumption;
    }

    public synchronized void forget(Long orderId) {
        meterStartByOrderId.remove(orderId);
        activeTransactionOrderIds.remove(orderId);
        disconnectedTransactionOrderIds.remove(orderId);
    }

    /**
     * 当前 WebSocket 真正断开后保留“交易未结束”状态，但允许下一次 StartTransaction 建立新的计量分段。
     */
    public synchronized void markDisconnected(Long orderId) {
        if (orderId != null && activeTransactionOrderIds.contains(orderId)) {
            disconnectedTransactionOrderIds.add(orderId);
        }
    }

    /**
     * 只有收到并接受 StartTransaction 后才认为设备交易处于活跃状态；收到 StopTransaction 后清除。
     * 业务端据此避免在设备仍持续上报 MeterValues 时提前结算，造成订单终态与 OCPP 交易状态分叉。
     */
    public synchronized boolean isTransactionActive(Long orderId) {
        return orderId != null && activeTransactionOrderIds.contains(orderId);
    }
}
