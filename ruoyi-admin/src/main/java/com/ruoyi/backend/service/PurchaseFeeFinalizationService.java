package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.dto.OrderActualFeeUpdateDTO;
import com.ruoyi.backend.enums.PaymentType;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * 汇总保险部、牌证部确认的实际费用，并控制车主尾款前的差额确认。
 */
@Service
@RequiredArgsConstructor
public class PurchaseFeeFinalizationService {

    public static final String STATUS_COLLECTING = "collecting";
    public static final String STATUS_OWNER_CONFIRMATION_REQUIRED = "owner_confirmation_required";
    public static final String STATUS_CONFIRMED = "confirmed";

    private final DistOrderMapper orderMapper;
    private final CarOrderInfoMapper orderInfoMapper;
    private final BusinessOutboxService outboxService;

    @Transactional(rollbackFor = Exception.class)
    public void recordActualFees(OrderActualFeeUpdateDTO dto) {
        CarOrder order = requireOrder(dto.getOrderId());
        if (order.getFinalPaymentPaidTime() != null) {
            throw new ServiceException("尾款或首付差额已支付，不能再修改落地费用");
        }
        assertFeeRange(dto.getPurchaseTaxCents(), "购置税");
        assertFeeRange(dto.getInsuranceCents(), "保险费");
        assertFeeRange(dto.getLicenseFeeCents(), "上牌服务费");
        CarOrderInfo info = requireInfo(dto.getOrderId());
        if (dto.getPurchaseTaxCents() != null) {
            info.setConfirmedPurchaseTaxCents(dto.getPurchaseTaxCents());
        }
        if (dto.getInsuranceCents() != null) {
            info.setConfirmedInsuranceCents(dto.getInsuranceCents());
        }
        if (dto.getLicenseFeeCents() != null) {
            info.setConfirmedLicenseFeeCents(dto.getLicenseFeeCents());
        }
        String nextStatus = resolveStatus(info);
        LambdaUpdateWrapper<CarOrderInfo> update = new LambdaUpdateWrapper<CarOrderInfo>()
            .eq(CarOrderInfo::getOrderId, dto.getOrderId())
            /*
             * 费用登记和尾款回调可能并发。只有订单在数据库中仍未支付尾款时才允许更新，
             * 防止经办人基于旧页面提交的数据覆盖付款时已经锁定的最终金额。
             */
            .exists("SELECT 1 FROM car_order fee_order WHERE fee_order.id = car_order_info.order_id "
                + "AND fee_order.final_payment_paid_time IS NULL")
            .set(dto.getPurchaseTaxCents() != null, CarOrderInfo::getConfirmedPurchaseTaxCents,
                dto.getPurchaseTaxCents())
            .set(dto.getInsuranceCents() != null, CarOrderInfo::getConfirmedInsuranceCents,
                dto.getInsuranceCents())
            .set(dto.getLicenseFeeCents() != null, CarOrderInfo::getConfirmedLicenseFeeCents,
                dto.getLicenseFeeCents())
            .set(CarOrderInfo::getFeeAdjustmentStatus, nextStatus);
        if (orderInfoMapper.update(null, update) != 1) {
            throw new ServiceException("订单费用已变化或尾款已支付，请刷新后重试");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void confirmByOwner(Long ownerUserId, Long orderId) {
        CarOrder order = requireOrder(orderId);
        if (!Objects.equals(ownerUserId, order.getCustomerUserId())
            && !Objects.equals(ownerUserId, order.getUserId())) {
            throw new ServiceException("只能由购车人本人确认落地费用");
        }
        if (order.getFinalPaymentPaidTime() != null) {
            throw new ServiceException("尾款或首付差额已支付，无需重复确认");
        }
        CarOrderInfo info = requireInfo(orderId);
        assertAllActualFeesPresent(info);

        FinalAmounts amounts;
        try {
            amounts = calculateFinalAmounts(order.getPaymentType(), info.getCarPriceCents(),
                info.getLoanAmountCents(), info.getConfirmedPurchaseTaxCents(),
                info.getConfirmedInsuranceCents(), info.getConfirmedLicenseFeeCents());
        } catch (ArithmeticException exception) {
            throw new ServiceException("订单最终金额超出系统可处理范围，请核对车辆价格和落地费用");
        }
        long finalTotal = amounts.totalLandingCents();
        long finalUpfront = amounts.upfrontPaymentCents();
        long cashVehicleAmount = amounts.vehicleDownPaymentCents();

        /*
         * 车主打开确认页后，保险部或牌证部仍可能修改金额。确认时必须带上车主实际看到的
         * 三项费用和旧状态作为 CAS 条件；任一值已变化就要求刷新，不能用旧快照覆盖新费用。
         */
        LambdaUpdateWrapper<CarOrderInfo> confirmUpdate = new LambdaUpdateWrapper<CarOrderInfo>()
            .eq(CarOrderInfo::getOrderId, orderId)
            .eq(CarOrderInfo::getConfirmedPurchaseTaxCents, info.getConfirmedPurchaseTaxCents())
            .eq(CarOrderInfo::getConfirmedInsuranceCents, info.getConfirmedInsuranceCents())
            .eq(CarOrderInfo::getConfirmedLicenseFeeCents, info.getConfirmedLicenseFeeCents())
            .eq(info.getFeeAdjustmentStatus() != null, CarOrderInfo::getFeeAdjustmentStatus,
                info.getFeeAdjustmentStatus())
            .isNull(info.getFeeAdjustmentStatus() == null, CarOrderInfo::getFeeAdjustmentStatus)
            .exists("SELECT 1 FROM car_order confirm_order WHERE confirm_order.id = car_order_info.order_id "
                + "AND confirm_order.final_payment_paid_time IS NULL")
            .set(CarOrderInfo::getTotalCents, finalTotal)
            .set(CarOrderInfo::getVehicleDownPaymentCents, cashVehicleAmount)
            .set(CarOrderInfo::getUpfrontPaymentCents, finalUpfront)
            // down_payment_cents 是历史兼容列，继续镜像购车需自付合计。
            .set(CarOrderInfo::getDownPaymentCents, finalUpfront)
            .set(CarOrderInfo::getFeeAdjustmentStatus, STATUS_CONFIRMED);
        if (orderInfoMapper.update(null, confirmUpdate) != 1) {
            throw new ServiceException("订单落地费用已变化，请刷新后重新确认");
        }
        if (orderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            .eq(CarOrder::getId, orderId)
            .isNull(CarOrder::getFinalPaymentPaidTime)
            .set(CarOrder::getTotalAmount, finalTotal)
            .set(CarOrder::getPurchaseStage, "wait_final_payment")) != 1) {
            throw new ServiceException("订单状态已变化，请刷新后重试");
        }
        outboxService.append(
            "car_order", orderId, "PURCHASE_FEES_CONFIRMED",
            "PURCHASE_FEES_CONFIRMED:" + orderId,
            java.util.Map.of("orderId", orderId, "finalTotalCents", finalTotal,
                "finalUpfrontCents", finalUpfront)
        );
    }

    public void assertReadyForFinalPayment(Long orderId) {
        CarOrderInfo info = requireInfo(orderId);
        assertAllActualFeesPresent(info);
        if (!STATUS_CONFIRMED.equals(info.getFeeAdjustmentStatus())) {
            throw new ServiceException("请先确认保险费、购置税和上牌服务费的最终金额");
        }
    }

    private String resolveStatus(CarOrderInfo info) {
        if (!allActualFeesPresent(info)) {
            return STATUS_COLLECTING;
        }
        // 即使实收金额恰好等于报价，也必须由购车人确认；否则“报价未变化”会绕过
        // 车主对最终购置税、保险费和上牌服务费的知情确认。
        return STATUS_OWNER_CONFIRMATION_REQUIRED;
    }

    private void assertAllActualFeesPresent(CarOrderInfo info) {
        if (!allActualFeesPresent(info)) {
            throw new ServiceException("保险部和牌证部尚未完成全部落地费用确认");
        }
    }

    private boolean allActualFeesPresent(CarOrderInfo info) {
        return info.getConfirmedPurchaseTaxCents() != null
            && info.getConfirmedInsuranceCents() != null
            && info.getConfirmedLicenseFeeCents() != null;
    }

    private CarOrder requireOrder(Long orderId) {
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new ServiceException("购车订单不存在");
        }
        return order;
    }

    private CarOrderInfo requireInfo(Long orderId) {
        CarOrderInfo info = orderInfoMapper.selectById(orderId);
        if (info == null) {
            throw new ServiceException("购车订单缺少价格快照");
        }
        return info;
    }

    private long value(Long amount) {
        return amount == null ? 0L : amount;
    }

    private long addExact(Long... amounts) {
        long total = 0L;
        for (Long amount : amounts) {
            total = Math.addExact(total, value(amount));
        }
        return total;
    }

    /** 统一计算车主确认后的三项金额；显式 0 元费用必须参与而不能被当成“未配置”。 */
    public FinalAmounts calculateFinalAmounts(PaymentType paymentType, Long carPriceCents, Long loanAmountCents,
                                               Long purchaseTaxCents, Long insuranceCents, Long licenseFeeCents) {
        long carPrice = value(carPriceCents);
        long loanAmount = value(loanAmountCents);
        if (PaymentType.LOAN.equals(paymentType) && loanAmount > carPrice) {
            throw new ArithmeticException("loan principal exceeds vehicle price");
        }
        long totalLanding = addExact(carPrice, purchaseTaxCents, insuranceCents, licenseFeeCents);
        long vehicleDownPayment = PaymentType.LOAN.equals(paymentType)
            ? Math.subtractExact(carPrice, loanAmount)
            : carPrice;
        long upfrontPayment = PaymentType.LOAN.equals(paymentType)
            ? addExact(vehicleDownPayment, purchaseTaxCents, insuranceCents, licenseFeeCents)
            : totalLanding;
        return new FinalAmounts(totalLanding, vehicleDownPayment, upfrontPayment);
    }

    public record FinalAmounts(long totalLandingCents, long vehicleDownPaymentCents,
                               long upfrontPaymentCents) {
    }

    private void assertFeeRange(Long amount, String fieldName) {
        if (amount != null && (amount < 0L || amount > 1_000_000_000L)) {
            throw new ServiceException(fieldName + "必须在0至1000万元之间");
        }
    }
}
