package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.CarInsurancePolicy;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.enums.PaymentBizType;
import com.ruoyi.backend.mapper.CarInsurancePolicyMapper;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.backend.mapper.DistStoreRevenueDailySnapshotMapper;
import com.ruoyi.backend.mapper.DistStoreRevenueEventMapper;
import com.ruoyi.backend.mapper.DistStoreRevenueSnapshotMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 维护门店订单实收快照。
 *
 * <p>此服务只处理可明确归属门店的订单。充电订单当前没有门店归属字段，不能猜测归属后写入任一门店；
 * 待其数据模型补齐门店快照后再接入，避免统计串店。</p>
 */
@Service
@RequiredArgsConstructor
public class StoreRevenueSnapshotService {

    private final DistStoreRevenueSnapshotMapper snapshotMapper;
    private final DistStoreRevenueDailySnapshotMapper dailySnapshotMapper;
    private final DistStoreRevenueEventMapper eventMapper;
    private final DistOrderMapper carOrderMapper;
    private final DistAccessoryOrderMapper accessoryOrderMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistRescueOrderMapper rescueOrderMapper;
    private final CarInsurancePolicyMapper insurancePolicyMapper;

    @Transactional(rollbackFor = Exception.class)
    public void recordPayment(String eventId, PaymentBizType bizType, Long bizId, Long amountCents,
                              LocalDateTime paidTime) {
        adjust(eventId, "PAYMENT_COMPLETED", bizType, bizId, amountCents, paidTime, 1);
    }

    @Transactional(rollbackFor = Exception.class)
    public void rollbackPayment(String eventId, PaymentBizType bizType, Long bizId, Long amountCents,
                                LocalDateTime paidTime) {
        adjust(eventId, "PAYMENT_REFUNDED", bizType, bizId, amountCents == null ? null : -amountCents,
            paidTime, -1);
    }

    private void adjust(String eventId, String eventType, PaymentBizType bizType, Long bizId, Long deltaCents,
                        LocalDateTime occurredTime, int orderCountDelta) {
        if (bizId == null || deltaCents == null || deltaCents == 0L || occurredTime == null) {
            return;
        }
        Long storeId = resolveStoreId(bizType, bizId);
        if (storeId == null) {
            return;
        }
        String claimEventId = normalizeEventId(eventId, eventType, bizType, bizId, deltaCents, occurredTime);
        if (eventMapper.claim(claimEventId, eventType, bizType.name(), bizId, deltaCents, occurredTime) != 1) {
            return;
        }
        snapshotMapper.adjustRevenue(storeId, deltaCents, occurredTime);
        dailySnapshotMapper.adjustDailyRevenue(storeId, occurredTime.toLocalDate(), deltaCents, orderCountDelta);
    }

    private String normalizeEventId(String eventId, String eventType, PaymentBizType bizType, Long bizId,
                                    long amountCents, LocalDateTime occurredTime) {
        if (eventId != null && !eventId.isBlank()) {
            return eventId.trim();
        }
        // 仅兼容历史直接调用方；正式 Outbox/MQ 事件始终携带 eventId。
        return "legacy:" + eventType + ":" + bizType.name() + ":" + bizId + ":" + amountCents + ":" + occurredTime;
    }

    private Long resolveStoreId(PaymentBizType bizType, Long bizId) {
        return switch (bizType) {
            case CAR_ORDER, CAR_DEPOSIT, CAR_FINAL_PAYMENT -> storeId(carOrderMapper.selectById(bizId));
            case ACCESSORY_ORDER -> storeId(accessoryOrderMapper.selectById(bizId));
            case MAINTENANCE_ORDER -> storeId(maintenanceOrderMapper.selectById(bizId));
            case RESCUE_ORDER -> storeId(rescueOrderMapper.selectById(bizId));
            case INSURANCE_POLICY -> insuranceStoreId(bizId);
            case CAR_REPAYMENT, CHARGING_ORDER -> null;
        };
    }

    private Long insuranceStoreId(Long policyId) {
        CarInsurancePolicy policy = insurancePolicyMapper.selectById(policyId);
        return policy == null ? null : storeId(carOrderMapper.selectById(policy.getOrderId()));
    }

    private Long storeId(CarOrder order) {
        return order == null ? null : order.getStoreId();
    }

    private Long storeId(DistAccessoryOrder order) {
        return order == null ? null : order.getStoreId();
    }

    private Long storeId(DistMaintenanceOrder order) {
        return order == null ? null : order.getStoreId();
    }

    private Long storeId(DistRescueOrder order) {
        return order == null ? null : order.getStoreId();
    }
}
