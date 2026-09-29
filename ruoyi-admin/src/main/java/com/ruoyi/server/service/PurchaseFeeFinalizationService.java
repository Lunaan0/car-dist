package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.dto.OrderActualFeeUpdateDTO;
import com.ruoyi.server.entity.dto.OrderFinalFeeSaveDTO;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.PaymentBizType;
import com.ruoyi.server.enums.PaymentType;
import com.ruoyi.server.enums.SettlementStatus;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 汇总五项客户应付费用，并控制后台确认、车主确认和尾款支付之间的状态顺序。
 *
 * <p>客户服务费、GPS费、购置税、保险费和上牌服务费共同进入车主应付金额；
 * {@link CarOrder#getServiceFee()} 是员工交付收益，只在同一后台表单中维护，不参与车主金额计算。</p>
 */
@Service
public class PurchaseFeeFinalizationService {

    public static final String STATUS_COLLECTING = "collecting";
    public static final String STATUS_BACKEND_CONFIRMATION_REQUIRED = "backend_confirmation_required";
    public static final String STATUS_OWNER_CONFIRMATION_REQUIRED = "owner_confirmation_required";
    public static final String STATUS_CONFIRMED = "confirmed";

    /**
     * 新合同流程在订单领取时锁定五项签约报价，并由车主在签约前确认。
     * 对这类订单，锁定报价就是最终费用依据，不再等待保险、牌证部门重复登记相同费用。
     */
    public static boolean hasConfirmedContractQuote(CarOrderInfo info) {
        return info != null && Integer.valueOf(2).equals(info.getContractFeeFlowVersion())
            && "confirmed".equals(info.getContractFeeStatus())
            && info.getContractCustomerServiceFeeCents() != null
            && info.getContractGpsFeeCents() != null
            && info.getContractPurchaseTaxCents() != null
            && info.getContractInsuranceCents() != null
            && info.getContractLicenseFeeCents() != null;
    }

    /** 交车和流程门禁共用的最终费用确认口径：旧流程看最终费用状态，新合同流程看完整已确认报价。 */
    public static boolean isFinalFeeConfirmed(CarOrderInfo info) {
        if (info == null) {
            return false;
        }
        if (Integer.valueOf(2).equals(info.getContractFeeFlowVersion())) {
            return hasConfirmedContractQuote(info);
        }
        return STATUS_CONFIRMED.equals(info.getFeeAdjustmentStatus());
    }

    private final DistOrderMapper orderMapper;
    private final CarOrderInfoMapper orderInfoMapper;
    private final IBusinessOutboxService outboxService;
    private final IUniversalPaymentService universalPaymentService;

    @Autowired
    public PurchaseFeeFinalizationService(DistOrderMapper orderMapper, CarOrderInfoMapper orderInfoMapper,
                                         IBusinessOutboxService outboxService,
                                         IUniversalPaymentService universalPaymentService) {
        this.orderMapper = orderMapper;
        this.orderInfoMapper = orderInfoMapper;
        this.outboxService = outboxService;
        this.universalPaymentService = universalPaymentService;
    }

    /** 兼容既有纯计算/阶段校验单元测试；真实业务 Bean 始终使用四参数构造器。 */
    public PurchaseFeeFinalizationService(DistOrderMapper orderMapper, CarOrderInfoMapper orderInfoMapper,
                                         IBusinessOutboxService outboxService) {
        this(orderMapper, orderInfoMapper, outboxService, null);
    }

    /**
     * 保险或牌证部门分次登记实额。任一客户费用发生变化，都必须撤销后台和车主确认；
     * 若已经创建尾款支付单，则先关闭渠道交易，避免旧金额继续可付。
     */
    @Transactional(rollbackFor = Exception.class)
    public void recordActualFees(OrderActualFeeUpdateDTO dto) {
        CarOrder order = requireOrder(dto.getOrderId());
        if (order.getContractSignedTime() != null) {
            throw new ServiceException("合同已签署，五项用户应付费用已锁定，不能登记或修改实额");
        }
        if (order.getFinalPaymentPaidTime() != null) {
            throw new ServiceException("尾款或首付差额已支付，不能再修改最终费用");
        }
        assertFeeFinalizationAvailable(order);
        assertFeeRange(dto.getPurchaseTaxCents(), "购置税");
        assertFeeRange(dto.getInsuranceCents(), "保险费");
        assertFeeRange(dto.getLicenseFeeCents(), "上牌服务费");

        CarOrderInfo info = requireInfo(dto.getOrderId());
        Long purchaseTax = dto.getPurchaseTaxCents() == null
            ? info.getConfirmedPurchaseTaxCents() : dto.getPurchaseTaxCents();
        Long insurance = dto.getInsuranceCents() == null
            ? info.getConfirmedInsuranceCents() : dto.getInsuranceCents();
        Long licenseFee = dto.getLicenseFeeCents() == null
            ? info.getConfirmedLicenseFeeCents() : dto.getLicenseFeeCents();
        boolean changed = !Objects.equals(purchaseTax, info.getConfirmedPurchaseTaxCents())
            || !Objects.equals(insurance, info.getConfirmedInsuranceCents())
            || !Objects.equals(licenseFee, info.getConfirmedLicenseFeeCents());
        if (!changed) {
            return;
        }

        universalPaymentService.closePendingPayment(
            PaymentBizType.CAR_FINAL_PAYMENT, order.getId(), "FINAL_FEE_CHANGED");
        long currentRevision = revision(info);
        String nextStatus = resolveDraftStatus(info.getCustomerServiceFeeCents(), info.getGpsFeeCents(),
            purchaseTax, insurance, licenseFee);
        LambdaUpdateWrapper<CarOrderInfo> update = customerFeeUpdateGuard(order.getId(), currentRevision)
            .set(CarOrderInfo::getConfirmedPurchaseTaxCents, purchaseTax)
            .set(CarOrderInfo::getConfirmedInsuranceCents, insurance)
            .set(CarOrderInfo::getConfirmedLicenseFeeCents, licenseFee)
            .set(CarOrderInfo::getFeeAdjustmentStatus, nextStatus)
            .set(CarOrderInfo::getBackendFeeConfirmedBy, null)
            .set(CarOrderInfo::getBackendFeeConfirmedTime, null)
            .set(CarOrderInfo::getFeeRevision, currentRevision + 1L);
        if (orderInfoMapper.update(null, update) != 1) {
            throw new ServiceException("订单费用已变化或尾款已支付，请刷新后重试");
        }
        long nextRevision = currentRevision + 1L;
        syncFeeStageAndPublish(order, info, nextStatus, nextRevision,
            missingFeeItems(info.getCustomerServiceFeeCents(), info.getGpsFeeCents(),
                purchaseTax, insurance, licenseFee));
    }

    /** 后台保存统一费用表单；confirm=true 时直接进入等待车主确认状态。 */
    @Transactional(rollbackFor = Exception.class)
    public void saveFinalFees(Long orderId, OrderFinalFeeSaveDTO dto, Long operatorId, boolean confirm) {
        CarOrder order = requireOrder(orderId);
        CarOrderInfo info = requireInfo(orderId);
        long currentRevision = revision(info);
        if (!Objects.equals(dto.getFeeRevision(), currentRevision)) {
            throw new ServiceException("订单费用已被其他操作更新，请刷新后重试");
        }
        validateFinalFeeForm(dto);
        boolean contractSigned = order.getContractSignedTime() != null;
        if (contractSigned) {
            // 合同签署后客户应付金额以签约快照为准。员工交付费仍可编辑，
            // 但同一请求中的客户费用必须原样回传，且不能再次发起费用确认。
            assertSignedContractFeesUnchanged(info, dto);
            if (confirm) {
                throw new ServiceException("合同已签署，五项用户应付费用已锁定，不能再次确认或修改");
            }
        }
        SettlementStatus employeeStatus = SettlementStatus.fromCode(dto.getEmployeeDeliveryFeeStatus());
        if (employeeStatus == null) {
            throw new ServiceException("员工交付费结算状态不合法");
        }
        if (SettlementStatus.SETTLED.equals(employeeStatus) && order.getFinalPaymentPaidTime() == null) {
            throw new ServiceException("尾款尚未到账，不能将员工交付费标记为已结算");
        }

        boolean customerFeeChanged = !contractSigned && customerFeeChanged(info, dto);
        if ((customerFeeChanged || confirm) && order.getFinalPaymentPaidTime() != null) {
            throw new ServiceException("尾款或首付差额已支付，不能再修改或确认客户应付费用");
        }
        if (customerFeeChanged || confirm) {
            assertFeeFinalizationAvailable(order);
        }
        if (customerFeeChanged) {
            universalPaymentService.closePendingPayment(
                PaymentBizType.CAR_FINAL_PAYMENT, orderId, "FINAL_FEE_CHANGED");
        }

        if (customerFeeChanged || confirm) {
            String nextStatus = confirm ? STATUS_OWNER_CONFIRMATION_REQUIRED
                : STATUS_BACKEND_CONFIRMATION_REQUIRED;
            LambdaUpdateWrapper<CarOrderInfo> infoUpdate = customerFeeUpdateGuard(orderId, currentRevision)
                .set(CarOrderInfo::getCustomerServiceFeeCents, dto.getCustomerServiceFeeCents())
                .set(CarOrderInfo::getGpsFeeCents, dto.getGpsFeeCents())
                .set(CarOrderInfo::getConfirmedPurchaseTaxCents, dto.getPurchaseTaxCents())
                .set(CarOrderInfo::getConfirmedInsuranceCents, dto.getInsuranceCents())
                .set(CarOrderInfo::getConfirmedLicenseFeeCents, dto.getLicenseFeeCents())
                .set(CarOrderInfo::getFeeAdjustmentStatus, nextStatus)
                .set(CarOrderInfo::getBackendFeeConfirmedBy, confirm ? operatorId : null)
                .set(CarOrderInfo::getBackendFeeConfirmedTime, confirm ? LocalDateTime.now() : null)
                .set(CarOrderInfo::getFeeRevision, currentRevision + 1L);
            if (orderInfoMapper.update(null, infoUpdate) != 1) {
                throw new ServiceException("订单费用已变化或尾款已支付，请刷新后重试");
            }
            long nextRevision = currentRevision + 1L;
            syncFeeStageAndPublish(order, info, nextStatus, nextRevision,
                missingFeeItems(dto.getCustomerServiceFeeCents(), dto.getGpsFeeCents(),
                    dto.getPurchaseTaxCents(), dto.getInsuranceCents(), dto.getLicenseFeeCents()));
        }

        updateEmployeeDeliveryFee(order, dto, employeeStatus);
    }

    @Transactional(rollbackFor = Exception.class)
    public void confirmByOwner(Long ownerUserId, Long orderId, Long expectedRevision) {
        CarOrder order = requireOrder(orderId);
        if (!Objects.equals(ownerUserId, order.getCustomerUserId())
            && !Objects.equals(ownerUserId, order.getUserId())) {
            throw new ServiceException("只能由购车人本人确认最终费用");
        }
        if (order.getFinalPaymentPaidTime() != null) {
            throw new ServiceException("尾款或首付差额已支付，无需重复确认");
        }
        assertFeeFinalizationAvailable(order);
        CarOrderInfo info = requireInfo(orderId);
        long currentRevision = revision(info);
        if (expectedRevision == null || expectedRevision.longValue() != currentRevision) {
            throw new ServiceException("订单费用版本已变化，请刷新后重新确认");
        }
        assertAllCustomerFeesPresent(info);
        if (!STATUS_OWNER_CONFIRMATION_REQUIRED.equals(info.getFeeAdjustmentStatus())) {
            throw new ServiceException("请等待后台确认全部最终费用后再操作");
        }

        FinalAmounts amounts;
        try {
            amounts = calculateFinalAmounts(order.getPaymentType(), info.getCarPriceCents(),
                info.getLoanAmountCents(), info.getFreeCarSubsidyAppliedCents(),
                info.getConfirmedPurchaseTaxCents(),
                info.getConfirmedInsuranceCents(), info.getConfirmedLicenseFeeCents(),
                info.getCustomerServiceFeeCents(), info.getGpsFeeCents());
        } catch (ArithmeticException exception) {
            throw new ServiceException("订单最终金额超出系统可处理范围，请核对车辆价格和最终费用");
        }

        LambdaUpdateWrapper<CarOrderInfo> confirmUpdate = customerFeeUpdateGuard(orderId, currentRevision)
            .eq(CarOrderInfo::getFeeAdjustmentStatus, STATUS_OWNER_CONFIRMATION_REQUIRED)
            .eq(CarOrderInfo::getCustomerServiceFeeCents, info.getCustomerServiceFeeCents())
            .eq(CarOrderInfo::getGpsFeeCents, info.getGpsFeeCents())
            .eq(CarOrderInfo::getConfirmedPurchaseTaxCents, info.getConfirmedPurchaseTaxCents())
            .eq(CarOrderInfo::getConfirmedInsuranceCents, info.getConfirmedInsuranceCents())
            .eq(CarOrderInfo::getConfirmedLicenseFeeCents, info.getConfirmedLicenseFeeCents())
            .set(CarOrderInfo::getTotalCents, amounts.totalLandingCents())
            .set(CarOrderInfo::getVehicleDownPaymentCents, amounts.vehicleDownPaymentCents())
            .set(CarOrderInfo::getUpfrontPaymentCents, amounts.upfrontPaymentCents())
            // down_payment_cents 是历史兼容列，继续镜像购车需自付合计。
            .set(CarOrderInfo::getDownPaymentCents, amounts.upfrontPaymentCents())
            .set(CarOrderInfo::getFeeAdjustmentStatus, STATUS_CONFIRMED)
            .set(CarOrderInfo::getFeeRevision, currentRevision + 1L);
        if (orderInfoMapper.update(null, confirmUpdate) != 1) {
            throw new ServiceException("订单最终费用已变化，请刷新后重新确认");
        }
        if (orderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            .eq(CarOrder::getId, orderId)
            .isNull(CarOrder::getFinalPaymentPaidTime)
            .and(wrapper -> wrapper.isNotNull(CarOrder::getDepositPaidTime)
                .or().eq(CarOrder::getPaymentType, PaymentType.FREE_CAR))
            .isNotNull(CarOrder::getContractSignedTime)
            .isNull(CarOrder::getDeliveredTime)
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .set(CarOrder::getTotalAmount, amounts.totalLandingCents())
            .set(CarOrder::getPurchaseStage, "wait_final_payment")) != 1) {
            throw new ServiceException("订单状态已变化，请刷新后重试");
        }
        outboxService.append("car_order", orderId, "PURCHASE_FEES_CONFIRMED",
            "PURCHASE_FEES_CONFIRMED:" + orderId + ":" + (currentRevision + 1L),
            Map.of("orderId", orderId, "finalTotalCents", amounts.totalLandingCents(),
                "finalUpfrontCents", amounts.upfrontPaymentCents(),
                "feeRevision", currentRevision + 1L));
    }

    private void updateEmployeeDeliveryFee(CarOrder order, OrderFinalFeeSaveDTO dto,
                                           SettlementStatus employeeStatus) {
        if (Objects.equals(order.getServiceFee(), dto.getEmployeeDeliveryFeeCents())
            && Objects.equals(order.getServiceFeeStatus(), employeeStatus)) {
            return;
        }
        LambdaUpdateWrapper<CarOrder> update = new LambdaUpdateWrapper<CarOrder>()
            .eq(CarOrder::getId, order.getId())
            .eq(order.getServiceFee() != null, CarOrder::getServiceFee, order.getServiceFee())
            .isNull(order.getServiceFee() == null, CarOrder::getServiceFee)
            .eq(order.getServiceFeeStatus() != null, CarOrder::getServiceFeeStatus, order.getServiceFeeStatus())
            .isNull(order.getServiceFeeStatus() == null, CarOrder::getServiceFeeStatus)
            .set(CarOrder::getServiceFee, dto.getEmployeeDeliveryFeeCents())
            .set(CarOrder::getServiceFeeStatus, employeeStatus);
        if (orderMapper.update(null, update) != 1) {
            throw new ServiceException("员工交付费已被其他操作更新，请刷新后重试");
        }
    }

    private LambdaUpdateWrapper<CarOrderInfo> customerFeeUpdateGuard(Long orderId, long revision) {
        return new LambdaUpdateWrapper<CarOrderInfo>()
            .eq(CarOrderInfo::getOrderId, orderId)
            .eq(CarOrderInfo::getFeeRevision, revision)
            /*
             * 最终费用写入与支付回调可能并发。除支付交易自身的状态锁外，这个数据库条件
             * 再次保证已经到账的订单不能被旧页面覆盖。
             */
            .exists("SELECT 1 FROM car_order fee_order WHERE fee_order.id = car_order_info.order_id "
                + "AND fee_order.final_payment_paid_time IS NULL "
                + "AND (fee_order.deposit_paid_time IS NOT NULL OR fee_order.payment_type = 'free_car') "
                + "AND fee_order.contract_signed_time IS NOT NULL "
                + "AND fee_order.delivered_time IS NULL "
                + "AND fee_order.order_status <> 'canceled'");
    }

    private boolean customerFeeChanged(CarOrderInfo info, OrderFinalFeeSaveDTO dto) {
        return !Objects.equals(info.getCustomerServiceFeeCents(), dto.getCustomerServiceFeeCents())
            || !Objects.equals(info.getGpsFeeCents(), dto.getGpsFeeCents())
            || !Objects.equals(info.getConfirmedPurchaseTaxCents(), dto.getPurchaseTaxCents())
            || !Objects.equals(info.getConfirmedInsuranceCents(), dto.getInsuranceCents())
            || !Objects.equals(info.getConfirmedLicenseFeeCents(), dto.getLicenseFeeCents());
    }

    /** 新流程使用合同快照；旧流程没有该快照时，以签署前现存的最终费用作为锁定值。 */
    private void assertSignedContractFeesUnchanged(CarOrderInfo info, OrderFinalFeeSaveDTO dto) {
        Long customerServiceFee = lockedFee(info.getContractCustomerServiceFeeCents(), info.getCustomerServiceFeeCents());
        Long gpsFee = lockedFee(info.getContractGpsFeeCents(), info.getGpsFeeCents());
        Long purchaseTax = lockedFee(info.getContractPurchaseTaxCents(), info.getConfirmedPurchaseTaxCents());
        Long insurance = lockedFee(info.getContractInsuranceCents(), info.getConfirmedInsuranceCents());
        Long licenseFee = lockedFee(info.getContractLicenseFeeCents(), info.getConfirmedLicenseFeeCents());
        if (!matchesLockedFee(customerServiceFee, dto.getCustomerServiceFeeCents())
            || !matchesLockedFee(gpsFee, dto.getGpsFeeCents())
            || !matchesLockedFee(purchaseTax, dto.getPurchaseTaxCents())
            || !matchesLockedFee(insurance, dto.getInsuranceCents())
            || !matchesLockedFee(licenseFee, dto.getLicenseFeeCents())) {
            throw new ServiceException("合同已签署，五项用户应付费用已锁定，不能修改");
        }
    }

    /** 历史订单没有可用合同快照或最终费用时保持只读；允许员工结算，但不写入客户金额。 */
    private boolean matchesLockedFee(Long lockedFee, Long submittedFee) {
        return lockedFee == null || Objects.equals(lockedFee, submittedFee);
    }

    private Long lockedFee(Long contractFee, Long existingFee) {
        return contractFee != null ? contractFee : existingFee;
    }

    private void validateFinalFeeForm(OrderFinalFeeSaveDTO dto) {
        assertFeeRange(dto.getCustomerServiceFeeCents(), "客户服务费");
        assertFeeRange(dto.getGpsFeeCents(), "GPS费");
        assertFeeRange(dto.getPurchaseTaxCents(), "购置税");
        assertFeeRange(dto.getInsuranceCents(), "保险费");
        assertFeeRange(dto.getLicenseFeeCents(), "上牌服务费");
        assertFeeRange(dto.getEmployeeDeliveryFeeCents(), "员工交付费");
    }

    private String resolveDraftStatus(Long customerServiceFee, Long gpsFee, Long purchaseTax,
                                      Long insurance, Long licenseFee) {
        return allCustomerFeesPresent(customerServiceFee, gpsFee, purchaseTax, insurance, licenseFee)
            ? STATUS_BACKEND_CONFIRMATION_REQUIRED : STATUS_COLLECTING;
    }

    /**
     * 实际放款会改变订单自付金额，因此必须撤销车主已经确认的旧金额；但各部门已登记的
     * 五项费用仍然有效，不应因为放款动作被降级成“重新采集”。
     */
    public String resolveStatusAfterFunding(CarOrderInfo info) {
        if (hasConfirmedContractQuote(info)) {
            // 银行核准或实际放款改变首付计算时，继续按车主已确认的签约报价结算，
            // 不再把订单退回到等待部门登记实际费用的阶段。
            return STATUS_CONFIRMED;
        }
        if (!allCustomerFeesPresent(info.getCustomerServiceFeeCents(), info.getGpsFeeCents(),
            info.getConfirmedPurchaseTaxCents(), info.getConfirmedInsuranceCents(),
            info.getConfirmedLicenseFeeCents())) {
            return STATUS_COLLECTING;
        }
        if (STATUS_OWNER_CONFIRMATION_REQUIRED.equals(info.getFeeAdjustmentStatus())
            || STATUS_CONFIRMED.equals(info.getFeeAdjustmentStatus())) {
            return STATUS_OWNER_CONFIRMATION_REQUIRED;
        }
        return STATUS_BACKEND_CONFIRMATION_REQUIRED;
    }

    /** 返回原始缺失费用名称，供任务事件和页面下一动作共同使用；明确登记为 0 元不算缺失。 */
    public List<String> missingFinalFeeItems(CarOrderInfo info) {
        if (hasConfirmedContractQuote(info)) {
            return List.of();
        }
        return missingFeeItems(info.getCustomerServiceFeeCents(), info.getGpsFeeCents(),
            info.getConfirmedPurchaseTaxCents(), info.getConfirmedInsuranceCents(),
            info.getConfirmedLicenseFeeCents());
    }

    private void assertAllCustomerFeesPresent(CarOrderInfo info) {
        if (!allCustomerFeesPresent(info.getCustomerServiceFeeCents(), info.getGpsFeeCents(),
            info.getConfirmedPurchaseTaxCents(), info.getConfirmedInsuranceCents(),
            info.getConfirmedLicenseFeeCents())) {
            throw new ServiceException("五项最终费用尚未全部登记");
        }
    }

    private boolean allCustomerFeesPresent(Long customerServiceFee, Long gpsFee, Long purchaseTax,
                                           Long insurance, Long licenseFee) {
        return customerServiceFee != null && gpsFee != null && purchaseTax != null
            && insurance != null && licenseFee != null;
    }

    /**
     * 费用状态和订单阶段必须在同一事务中同步，避免贷款已经放款后订单仍停留在待资料阶段。
     * 部门任务及通知通过 Outbox 异步重算，事件重放由费用版本组成的幂等键吸收。
     */
    private void syncFeeStageAndPublish(CarOrder order, CarOrderInfo info, String feeStatus,
                                        long revision, List<String> missingItems) {
        String purchaseStage = switch (feeStatus) {
            case STATUS_COLLECTING -> "wait_actual_fees";
            case STATUS_BACKEND_CONFIRMATION_REQUIRED -> "wait_backend_fee_confirmation";
            case STATUS_OWNER_CONFIRMATION_REQUIRED -> "wait_owner_fee_confirmation";
            case STATUS_CONFIRMED -> "wait_final_payment";
            default -> throw new ServiceException("最终费用状态不合法");
        };
        String repaymentStatus = info.getRepaymentStatus();
        boolean financeReady = !PaymentType.LOAN.equals(order.getPaymentType())
            || (repaymentStatus != null
                && List.of("approved", "funding_in_progress", "funded", "repaying", "settled")
                    .contains(repaymentStatus));
        // 贷款审批通过后即可完成费用确认并支付首付；放款必须等待首付支付完成。
        if (financeReady && orderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
                .eq(CarOrder::getId, order.getId())
                .isNull(CarOrder::getFinalPaymentPaidTime)
                .isNull(CarOrder::getDeliveredTime)
                .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
                .set(CarOrder::getPurchaseStage, purchaseStage)) != 1) {
            throw new ServiceException("订单状态已变化，请刷新后重试");
        }
        outboxService.append("car_order", order.getId(), "PURCHASE_FEE_STATUS_CHANGED",
            "PURCHASE_FEE_STATUS_CHANGED:" + order.getId() + ":" + revision + ":" + feeStatus,
            Map.of("orderId", order.getId(), "feeStatus", feeStatus,
                "feeRevision", revision, "missingItems", missingItems));
    }

    private List<String> missingFeeItems(Long customerServiceFee, Long gpsFee, Long purchaseTax,
                                         Long insurance, Long licenseFee) {
        java.util.ArrayList<String> missing = new java.util.ArrayList<>();
        if (customerServiceFee == null) missing.add("客户服务费");
        if (gpsFee == null) missing.add("GPS费");
        if (purchaseTax == null) missing.add("购置税");
        if (insurance == null) missing.add("保险费");
        if (licenseFee == null) missing.add("上牌服务费");
        return List.copyOf(missing);
    }

    private CarOrder requireOrder(Long orderId) {
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new ServiceException("购车订单不存在");
        }
        return order;
    }

    /** 最终费用属于合同后的尾款准备环节；免费车免定金，但仍必须完成购车合同。 */
    private void assertFeeFinalizationAvailable(CarOrder order) {
        if (CarOrderStatus.CANCELED.equals(order.getOrderStatus()) || order.getDeliveredTime() != null) {
            throw new ServiceException("已取消或已交付的订单不能确认最终费用");
        }
        if (!PaymentType.FREE_CAR.equals(order.getPaymentType()) && order.getDepositPaidTime() == null) {
            throw new ServiceException("请先完成购车定金支付");
        }
        if (order.getContractSignedTime() == null) {
            throw new ServiceException("购车合同完成签署后才能确认最终费用");
        }
    }

    private CarOrderInfo requireInfo(Long orderId) {
        CarOrderInfo info = orderInfoMapper.selectById(orderId);
        if (info == null) {
            throw new ServiceException("购车订单缺少价格快照");
        }
        return info;
    }

    private long revision(CarOrderInfo info) {
        return info.getFeeRevision() == null ? 0L : info.getFeeRevision();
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

    /**
     * 统一计算五项客户应付费用。显式 0 元必须参与完整性判断；员工交付费不在参数中，
     * 从接口层避免误把员工收益重复计入车主账单。
     */
    public FinalAmounts calculateFinalAmounts(PaymentType paymentType, Long carPriceCents, Long loanAmountCents,
                                               Long freeCarSubsidyAppliedCents,
                                               Long purchaseTaxCents, Long insuranceCents, Long licenseFeeCents,
                                               Long customerServiceFeeCents, Long gpsFeeCents) {
        long carPrice = value(carPriceCents);
        long loanAmount = value(loanAmountCents);
        long subsidy = PaymentType.FREE_CAR.equals(paymentType)
            ? value(freeCarSubsidyAppliedCents) : 0L;
        if (PaymentType.LOAN.equals(paymentType) && loanAmount > carPrice) {
            throw new ArithmeticException("loan principal exceeds vehicle price");
        }
        if (subsidy > Math.max(0L, carPrice)) {
            throw new ArithmeticException("free-car subsidy exceeds vehicle price");
        }
        long billableVehiclePrice = PaymentType.FREE_CAR.equals(paymentType)
            ? Math.max(0L, carPrice) : carPrice;
        long totalLanding = addExact(billableVehiclePrice, purchaseTaxCents, insuranceCents, licenseFeeCents,
            customerServiceFeeCents, gpsFeeCents);
        long vehicleDownPayment = PaymentType.LOAN.equals(paymentType)
            ? Math.subtractExact(carPrice, loanAmount)
            : PaymentType.FREE_CAR.equals(paymentType)
                ? Math.max(0L, Math.subtractExact(carPrice, subsidy)) : carPrice;
        long upfrontPayment = PaymentType.LOAN.equals(paymentType)
            ? addExact(vehicleDownPayment, purchaseTaxCents, insuranceCents, licenseFeeCents,
                customerServiceFeeCents, gpsFeeCents)
            : PaymentType.FREE_CAR.equals(paymentType)
                ? addExact(vehicleDownPayment, purchaseTaxCents, insuranceCents, licenseFeeCents,
                    customerServiceFeeCents, gpsFeeCents)
                : totalLanding;
        return new FinalAmounts(totalLanding, vehicleDownPayment, upfrontPayment);
    }

    public FinalAmounts calculateFinalAmounts(PaymentType paymentType, Long carPriceCents, Long loanAmountCents,
                                               Long purchaseTaxCents, Long insuranceCents, Long licenseFeeCents,
                                               Long customerServiceFeeCents, Long gpsFeeCents) {
        return calculateFinalAmounts(paymentType, carPriceCents, loanAmountCents, 0L,
            purchaseTaxCents, insuranceCents, licenseFeeCents, customerServiceFeeCents, gpsFeeCents);
    }

    /** 历史调用默认没有新增两项客户费用，保留该重载避免无关旧代码被迫改造。 */
    public FinalAmounts calculateFinalAmounts(PaymentType paymentType, Long carPriceCents, Long loanAmountCents,
                                               Long purchaseTaxCents, Long insuranceCents, Long licenseFeeCents) {
        return calculateFinalAmounts(paymentType, carPriceCents, loanAmountCents, purchaseTaxCents,
            insuranceCents, licenseFeeCents, 0L, 0L);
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
