package com.ruoyi.server.service;

import com.ruoyi.server.service.impl.DistBusinessAttributionSnapshotServiceImpl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.domain.BusinessOutbox;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.server.entity.domain.DistReferralRecord;
import com.ruoyi.server.entity.domain.DistFinanceLedger;
import com.ruoyi.server.entity.domain.DistIncomeAllocation;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.domain.DistUserRole;
import com.ruoyi.server.entity.domain.DistBusinessAttributionSnapshot;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.server.entity.dto.FixedNewCarCommissionRuleDTO;
import com.ruoyi.server.entity.dto.DeliveryRuleConfigDTO;
import com.ruoyi.server.entity.vo.OwnerReferralRewardRuleVO;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.ContractBizType;
import com.ruoyi.server.enums.ContractStatus;
import com.ruoyi.server.enums.ContractType;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.enums.UserRoleDistributorStatus;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.mapper.DistFinanceLedgerMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static com.ruoyi.server.service.IDistLoanReferralBenefitService.MODE_CASH;
import static com.ruoyi.server.service.IDistLoanReferralBenefitService.MODE_CASH_CONVERTED;
import static com.ruoyi.server.service.IDistLoanReferralBenefitService.MODE_LOAN_OFFSET;

/**
 * 将订单与合同事件编排为推荐现金奖、营销主管管理奖和门店推荐奖。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ReferralRewardOrchestrationService {

    private static final long DEFAULT_ORDER_REWARD_CENTS = 200_000L;
    private static final long DEFAULT_DELIVERY_REWARD_CENTS = 300_000L;
    private static final long SALESMAN_STORE_REWARD_CENTS = 1_000_000L;
    private static final long STORE_STORE_REWARD_CENTS = 3_000_000L;
    private final ObjectMapper objectMapper;
    private final DistOrderMapper orderMapper;
    @Autowired
    private CarOrderInfoMapper orderInfoMapper;
    private final IDistReferralRecordService referralRecordService;
    private final IDistReferralIncomeDetailService incomeDetailService;
    private final IDistUserRoleService userRoleService;
    private final IDistUserService userService;
    private final IDistStoreService storeService;
    private final IDeliveryRuleConfigService ruleConfigService;
    private final IDistIncomeCompatibilityDecisionService compatibilityService;
    private final IDistLoanReferralBenefitService loanReferralBenefitService;
    @Autowired
    private OwnerReferralProgramService ownerReferralProgramService;
    @Autowired
    private FinanceComplianceService financeComplianceService;
    @Autowired
    private DistFinanceLedgerMapper financeLedgerMapper;
    private final OwnerReferralV2RuleService ownerReferralV2RuleService;
    private final IDistRegionQualificationService regionQualificationService;
    private final IDistBusinessAttributionSnapshotService attributionSnapshotService;
    private final IDistContractSignRecordService contractSignRecordService;
    private final PromotionCodeService promotionCodeService;
    private final IBusinessOutboxService outboxService;

    @Transactional(rollbackFor = Exception.class)
    public void onBusinessEvent(BusinessOutbox event) {
        switch (event.getEventType()) {
            case "CAR_DEPOSIT_PAID" -> handleDepositPaid(event.getAggregateId());
            case "CAR_FINAL_PAYMENT_PAID" -> {
                markFinalPaymentReached(event.getAggregateId());
                createOrReleaseProvinceFixedReward(event.getAggregateId(), false);
            }
            case "VEHICLE_DELIVERED" -> {
                releaseCarRewards(event.getAggregateId());
                createOrReleaseProvinceFixedReward(event.getAggregateId(), true);
            }
            case "CAR_ORDER_CANCELLED" -> cancelUnpaidReferral(event.getAggregateId());
            case "PAYMENT_REFUNDED" -> reverseRefundedRewards(event);
            case "STORE_ACCOUNT_ENABLED" -> prepareStoreCooperationContract(event);
            case StoreReferralService.EVENT_STORE_REFERRAL_RECONCILE_REQUESTED ->
                reconcileStoreReferral(event);
            case "CONTRACT_SIGNED" -> {
                advanceDistributorAuthorizationContract(event);
                createStoreContractReward(event);
            }
            case "DISTRIBUTOR_AUTHORIZATION_PREPARE_REQUESTED" ->
                prepareDistributorAuthorizationForQualificationOrder(event);
            default -> {
                // 其他事件不会改变归属/奖励事实。
            }
        }
    }

    /**
     * 针对历史已支付定金订单补齐主管待生效归属。
     *
     * <p>只使用订单创建时的归属快照，绝不根据当前推广树重新寻找主管；因此后续换绑、升降级或
     * 平级主管变化不会改变历史订单受益人。财务服务按订单和主管维度幂等建立待生效归属。</p>
     *
     * @param orderId 需要对账的新车订单 ID
     * @return 本次订单是否仍满足管理奖的基础订单门禁
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean reconcileManagerBonusForOrder(Long orderId) {
        CarOrder order = orderId == null ? null : orderMapper.selectByIdForUpdate(orderId);
        if (!isEffectiveReferralOrder(order)) {
            return false;
        }
        if (financeComplianceService != null) {
            financeComplianceService.syncCarOrder(orderId);
        }
        return true;
    }

    /**
     * 定金事件是购车/分销 Saga 的入口：登记待授权资格、生成购车合同；
     * 推荐订单在全款或贷款订金到账后通过统一门禁并计入主管资格；主管收益由财务交付流程释放。
     * 三个动作都使用订单号或唯一业务号做幂等，安全支持 outbox 重放。
     */
    private void handleDepositPaid(Long orderId) {
        CarOrder order = orderMapper.selectByIdForUpdate(orderId);
        if (!isActiveOrder(order) || order.getDepositPaidTime() == null) {
            return;
        }
        Long ownerUserId = order.getCustomerUserId() == null ? order.getUserId() : order.getCustomerUserId();
        markDistributorAuthorizationPending(ownerUserId, order);
        // 新订单的合同只能在车主确认签约报价后创建；订金事件仍继续处理资格和奖励。
        CarOrderInfo info = orderInfoMapper == null ? null : orderInfoMapper.selectById(orderId);
        if (info == null || !Integer.valueOf(2).equals(info.getContractFeeFlowVersion())) {
            contractSignRecordService.preparePurchaseContract(ownerUserId, orderId);
        }
        accrueOrderRewardWhenEligible(order);
        DistReferralRecord record = findCarReferral(orderId);
        if (isEffectiveReferralOrder(order)) {
            // 推荐记录只参与直推资格和推荐现金奖统计；本人购车没有推荐记录时仍需更新推广链主管资格。
            if (record != null) {
                refreshManagerQualification(record.getReferrerId());
            }
        }
    }

    private void accrueOrderRewardWhenEligible(CarOrder order) {
        DistReferralRecord record = findCarReferral(order.getId());
        if (record == null || !isEffectiveReferralOrder(order)) {
            return;
        }
        FixedDirectCommission fixedDirectCommission = fixedDirectCommission(order, record);
        if (fixedDirectCommission != null) {
            syncFixedDirectCommissionRecord(order, record, fixedDirectCommission.amountCents(), false);
            if (cancelOpenDuplicateDirectReferralIncomes(record)) {
                record.setSettleStatus("review_required");
                referralRecordService.updateById(record);
            }
            return;
        }
        boolean ownerProgram = usesOwnerReferralProgram(record);
        String v3Mode = !ownerProgram || ownerReferralProgramService == null ? null
            : ownerReferralProgramService.onReferralDeposit(order, record);
        if (v3Mode != null && !MODE_LOAN_OFFSET.equals(v3Mode)) {
            // V3 的现金冻结、待选模式和免费车权益均由统一方案服务落库，避免 V2 编排重复记账。
            return;
        }
        String frozenMode = ownerProgram
            ? loanReferralBenefitService.freezeRewardMode(record.getReferrerId(), order, record) : null;
        if (v3Mode != null && MODE_LOAN_OFFSET.equals(v3Mode)) {
            record = findCarReferral(order.getId());
            record.setRuleVersion(OwnerReferralProgramService.RULE_VERSION);
            record.setRewardMode(MODE_LOAN_OFFSET);
            record.setRuleSnapshot("{\"version\":\"owner_referral_v3\",\"mode\":\"LOAN_OFFSET\"}");
            referralRecordService.updateById(record);
        }
        if (MODE_LOAN_OFFSET.equals(frozenMode)) {
            // 贷款抵扣订单不创建现金流水；交付后才绑定具体月供期次。
            record.setOrderBonusCents(0L);
            record.setDeliveryBonusCents(0L);
            record.setTotalBonusCents(0L);
            record.setOrderBonusPaid(0);
            record.setDeliveryBonusPaid(0);
            record.setBonusPaid(0);
            record.setStatus("deposit_paid");
            record.setSettleStatus("benefit_pending");
            referralRecordService.updateById(record);
            return;
        }
        OwnerReferralRewardRuleVO rule = ruleConfigService.getEffectiveOwnerReferralRewardRule();
        boolean v2Cash = MODE_CASH.equals(frozenMode);
        long orderReward = record.getOrderBonusCents() == null
            ? (v2Cash ? DEFAULT_ORDER_REWARD_CENTS
                : referralRewardCents(record, "orderRewardCents",
                    rule == null ? null : rule.getReferralOrderRewardCents(), DEFAULT_ORDER_REWARD_CENTS))
            : record.getOrderBonusCents();
        record.setOrderBonusCents(orderReward);
        record.setTotalBonusCents(orderReward
            + (record.getDeliveryBonusCents() == null ? 0L : record.getDeliveryBonusCents()));
        record.setStatus("deposit_paid");
        record.setOrderBonusPaid(v2Cash ? 1 : 0);
        record.setSettleStatus(v2Cash ? "partial" : "frozen");
        referralRecordService.updateById(record);

        createIncome(record.getReferrerId(), record, "car_order_bonus", "referral",
            record.getBusinessNo() + ":cash:2000", orderReward,
            v2Cash ? "available" : "pending", v2Cash ? order.getDepositPaidTime() : null,
            order.getCustomerUserId(), directPromoterRole(record));
    }

    private void markFinalPaymentReached(Long orderId) {
        CarOrder order = orderMapper.selectByIdForUpdate(orderId);
        if (!isActiveOrder(order) || order.getFinalPaymentPaidTime() == null) {
            return;
        }
        // 对账补放场景下即使定金事件曾中断，也能补齐第一段冻结奖励。
        accrueOrderRewardWhenEligible(order);
        DistReferralRecord record = findCarReferral(orderId);
        if (record == null) {
            return;
        }
        if (fixedDirectCommission(order, record) != null) {
            record.setOrderPaidTime(order.getFinalPaymentPaidTime());
            record.setStatus("final_payment_paid");
            record.setSettleStatus("pending");
            referralRecordService.updateById(record);
            return;
        }
        record.setOrderPaidTime(order.getFinalPaymentPaidTime());
        record.setStatus("final_payment_paid");
        boolean v2LoanOffset = OwnerReferralV2RuleService.RULE_VERSION.equals(record.getRuleVersion())
            && MODE_LOAN_OFFSET.equals(record.getRewardMode());
        boolean v2Cash = OwnerReferralV2RuleService.RULE_VERSION.equals(record.getRuleVersion())
            && MODE_CASH.equals(record.getRewardMode());
        record.setSettleStatus(v2LoanOffset ? "benefit_pending" : (v2Cash ? "partial" : "frozen"));
        referralRecordService.updateById(record);
    }

    private void accrueDeliveryReward(CarOrder order, DistReferralRecord record) {
        if (order.getDeliveredTime() == null || order.getContractSignedTime() == null
            || order.getFinalPaymentPaidTime() == null) {
            return;
        }
        OwnerReferralRewardRuleVO rule = ruleConfigService.getEffectiveOwnerReferralRewardRule();
        boolean v2Cash = OwnerReferralV2RuleService.RULE_VERSION.equals(record.getRuleVersion())
            && MODE_CASH.equals(record.getRewardMode());
        long deliveryReward = record.getDeliveryBonusCents() == null
            ? (v2Cash ? DEFAULT_DELIVERY_REWARD_CENTS
                : referralRewardCents(record, "deliveryRewardCents",
                    rule == null ? null : rule.getReferralDeliveryRewardCents(), DEFAULT_DELIVERY_REWARD_CENTS))
            : record.getDeliveryBonusCents();
        record.setDeliveryBonusCents(deliveryReward);
        record.setTotalBonusCents((record.getOrderBonusCents() == null ? 0L : record.getOrderBonusCents())
            + deliveryReward);
        referralRecordService.updateById(record);
        createIncome(record.getReferrerId(), record, "car_delivery_bonus", "referral",
            record.getBusinessNo() + ":cash:3000", deliveryReward,
            v2Cash ? "available" : "pending", v2Cash ? order.getDeliveredTime() : null,
            order.getCustomerUserId(), directPromoterRole(record));
    }

    private void releaseCarRewards(Long orderId) {
        CarOrder order = orderMapper.selectByIdForUpdate(orderId);
        if (!isActiveOrder(order)) return;
        DistReferralRecord record = findCarReferral(orderId);
        if (order == null || record == null || order.getDeliveredTime() == null
            || order.getFinalPaymentPaidTime() == null || order.getContractSignedTime() == null) {
            return;
        }
        accrueOrderRewardWhenEligible(order);
        record = findCarReferral(orderId);
        FixedDirectCommission fixedDirectCommission = fixedDirectCommission(order, record);
        if (fixedDirectCommission != null) {
            syncFixedDirectCommissionRecord(order, record, fixedDirectCommission.amountCents(), true);
            if (cancelOpenDuplicateDirectReferralIncomes(record)) {
                record.setSettleStatus("review_required");
                referralRecordService.updateById(record);
            }
            refreshManagerQualification(record.getReferrerId());
            return;
        }
        String v3Mode = !usesOwnerReferralProgram(record) || ownerReferralProgramService == null ? null
            : ownerReferralProgramService.onReferralDelivered(order, record);
        if (v3Mode != null) {
            if (MODE_LOAN_OFFSET.equals(v3Mode)) {
                loanReferralBenefitService.onReferralDelivered(record.getReferrerId(), orderId);
                record = findCarReferral(orderId);
                record.setStatus("completed");
                record.setDeliveryTime(order.getDeliveredTime());
                record.setSettleStatus("benefit_pending");
                record.setMilestoneCounted(1);
                referralRecordService.updateById(record);
            }
            refreshManagerQualification(record.getReferrerId());
            return;
        }
        boolean v2 = OwnerReferralV2RuleService.RULE_VERSION.equals(record.getRuleVersion());
        String deliveredMode = record.getRewardMode();
        if (v2 && MODE_LOAN_OFFSET.equals(deliveredMode)) {
            deliveredMode = loanReferralBenefitService.onReferralDelivered(record.getReferrerId(), orderId);
            record = findCarReferral(orderId);
        }
        if (!v2 || MODE_CASH.equals(deliveredMode)) {
            accrueDeliveryReward(order, record);
        }
        LocalDateTime availableAt = order.getDeliveredTime();
        if (!v2) {
            makeAvailable(record.getBusinessNo() + ":cash:2000", availableAt);
            makeAvailable(record.getBusinessNo() + ":cash:3000", availableAt);
        }
        boolean cashAvailable = !v2 || MODE_CASH.equals(deliveredMode)
            || MODE_CASH_CONVERTED.equals(deliveredMode);
        record.setOrderBonusPaid(cashAvailable ? 1 : 0);
        record.setDeliveryBonusPaid(cashAvailable ? 1 : 0);
        record.setBonusPaid(cashAvailable ? 1 : 0);
        record.setDeliveryTime(availableAt);
        record.setPaidAt(cashAvailable ? availableAt : null);
        record.setStatus("completed");
        record.setSettleStatus(cashAvailable ? "available" : "benefit_pending");
        if (!Integer.valueOf(1).equals(record.getMilestoneCounted())) {
            record.setMilestoneCounted(1);
        }
        referralRecordService.updateById(record);
        refreshManagerQualification(record.getReferrerId());
        if (!v2) {
            loanReferralBenefitService.onSuccessfulReferral(record.getReferrerId(), orderId);
        }
    }

    private void reverseRefundedRewards(BusinessOutbox event) {
        JsonNode payload = read(event);
        String bizType = payload.path("bizType").asText();
        if (!"CAR_DEPOSIT".equals(bizType)
            && !"CAR_FINAL_PAYMENT".equals(bizType) && !"CAR_ORDER".equals(bizType)) {
            return;
        }
        Long orderId = payload.path("bizId").asLong();
        CarOrder order = orderMapper.selectByIdForUpdate(orderId);
        DistReferralRecord record = findCarReferral(orderId);
        boolean wholeOrderCancelled = order != null
            && (CarOrderStatus.CANCELED.equals(order.getOrderStatus()) || order.getCancelledTime() != null);
        if ("CAR_FINAL_PAYMENT".equals(bizType) && !wholeOrderCancelled) {
            // 这里只是尾款/按揭首付差额退回，5000元定金仍然有效，订单也可重新支付。
            // 因此保留定金2000元现金奖或待交付月供权益，只把推荐记录退回定金阶段；
            // 真正的整单冲正由后续 CAR_DEPOSIT / CAR_ORDER 退款事件统一完成。
            resetReferralAfterFinalPaymentRefund(record);
            return;
        }
        List<DistReferralIncomeDetail> incomes = incomeDetailService.list(
            new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .eq(DistReferralIncomeDetail::getOrderId, orderId)
                .in(DistReferralIncomeDetail::getIncomeStatus, "pending", "available", "settled"));
        for (DistReferralIncomeDetail income : incomes) {
            if ("settled".equals(income.getIncomeStatus())) {
                createSettledIncomeRecovery(income, orderId);
            } else {
                income.setIncomeStatus("reversed");
                income.setReversedTime(LocalDateTime.now());
                incomeDetailService.updateById(income);
            }
        }
        if (record != null) {
            record.setStatus("cancelled");
            record.setSettleStatus("reversed");
            record.setCancelledTime(LocalDateTime.now());
            referralRecordService.updateById(record);
            // 定金退款会让“有效订单数”减少。未正式生效的主管资格和待签门店合作协议
            // 必须一起补偿，不能让过期的企宗电子签回调重新把用户升级为主管。
            if (!refreshManagerQualification(record.getReferrerId())) {
                contractSignRecordService.cancelPendingMarketingManagerContract(record.getReferrerId());
            }
        }
        loanReferralBenefitService.onReferralOrderRefund(orderId);
        if (ownerReferralProgramService != null) ownerReferralProgramService.onReferralInvalidated(orderId);
        if (("CAR_DEPOSIT".equals(bizType) || wholeOrderCancelled) && order != null) {
            compensateDistributorQualification(order);
            Long ownerUserId = order.getCustomerUserId() == null
                ? order.getUserId() : order.getCustomerUserId();
            contractSignRecordService.compensatePurchaseContractRefund(ownerUserId, orderId);
        }
    }

    private void cancelUnpaidReferral(Long orderId) {
        DistReferralRecord record = findCarReferral(orderId);
        if (record == null || "cancelled".equals(record.getStatus())) return;
        record.setStatus("cancelled");
        record.setSettleStatus("cancelled");
        record.setCancelledTime(LocalDateTime.now());
        referralRecordService.updateById(record);
        if (ownerReferralProgramService != null) ownerReferralProgramService.onReferralInvalidated(orderId);
    }

    /**
     * 推荐订单的统一生效门禁。全款和贷款订单均在订金支付成功后计入主管资格并产生管理奖，
     * 不再把合同、尾款或交付作为管理奖的前置条件。
     */
    private boolean isEffectiveReferralOrder(CarOrder order) {
        if (!isActiveOrder(order)) {
            return false;
        }
        return order.getDepositPaidTime() != null
            && !Boolean.FALSE.equals(order.getCommissionEligible());
    }

    /** 消息可能晚于取消到达；持有订单当前读行锁后才能授予资格或释放收益。 */
    private boolean isActiveOrder(CarOrder order) {
        return order != null && order.getOrderStatus() != null && order.getCancelledTime() == null
            && !CarOrderStatus.CANCELED.equals(order.getOrderStatus())
            && !CarOrderStatus.SKIPPED.equals(order.getOrderStatus());
    }

    private void resetReferralAfterFinalPaymentRefund(DistReferralRecord record) {
        if (record == null) return;
        boolean loanOffset = OwnerReferralV2RuleService.RULE_VERSION.equals(record.getRuleVersion())
            && MODE_LOAN_OFFSET.equals(record.getRewardMode());
        boolean v2Cash = OwnerReferralV2RuleService.RULE_VERSION.equals(record.getRuleVersion())
            && MODE_CASH.equals(record.getRewardMode());
        record.setOrderPaidTime(null);
        record.setStatus("deposit_paid");
        record.setSettleStatus(loanOffset ? "benefit_pending" : (v2Cash ? "partial" : "frozen"));
        record.setCancelledTime(null);
        referralRecordService.updateById(record);
    }

    private void createSettledIncomeRecovery(DistReferralIncomeDetail settledIncome, Long refundOrderId) {
        String businessNo = settledIncome.getBusinessNo() + ":REFUND_RECOVERY:" + refundOrderId;
        if (incomeDetailService.count(new LambdaQueryWrapper<DistReferralIncomeDetail>()
            .eq(DistReferralIncomeDetail::getBusinessNo, businessNo)) > 0) return;
        DistReferralIncomeDetail recovery = new DistReferralIncomeDetail();
        recovery.setUserId(settledIncome.getUserId());
        recovery.setReferralRecordId(settledIncome.getReferralRecordId());
        recovery.setOrderId(refundOrderId);
        recovery.setIncomeType("debt_recovery");
        recovery.setBusinessType("reverse");
        recovery.setBusinessNo(businessNo);
        recovery.setAmountCents(-Math.abs(settledIncome.getAmountCents() == null ? 0L : settledIncome.getAmountCents()));
        recovery.setIncomeStatus("available");
        recovery.setAvailableTime(LocalDateTime.now());
        // 退款追偿必须沿用原收益的来源门店，保证门店维度的正负流水可以一一对账。
        recovery.setStoreId(settledIncome.getStoreId());
        recovery.setSourceUserId(settledIncome.getSourceUserId());
        recovery.setSourceRole("refund_recovery");
        recovery.setRuleSnapshot("{\"version\":\"owner_referral_v2\",\"sourceIncomeId\":"
            + settledIncome.getId() + "}");
        recovery.setCreateBy("reward-refund-event");
        incomeDetailService.save(recovery);
    }

    /**
     * 定金只证明购车业务条件，不再直接授予分销权限。已有历史生效分销商保持原权益，
     * 不会因为新合同改造被回退为待签状态。
     */
    private void markDistributorAuthorizationPending(Long ownerUserId, CarOrder order) {
        if (ownerUserId == null) {
            throw new ServiceException("购车订单缺少车主，不能登记分销授权资格");
        }
        DistUserRole role = userRoleService.getOne(new LambdaQueryWrapper<DistUserRole>()
            .eq(DistUserRole::getUserId, ownerUserId)
            .last("FOR UPDATE"), false);
        boolean insert = role == null;
        if (insert) {
            role = new DistUserRole();
            role.setUserId(ownerUserId);
            role.setMgrTargetCount(configuredManagerTarget());
        }
        if (role.getDistributorStatus() != UserRoleDistributorStatus.EFFECTIVE
            || !Boolean.TRUE.equals(role.getIsDistributor())) {
            CarOrder currentQualificationOrder = role.getDistributorSourceOrderId() == null
                ? null : orderMapper.selectById(role.getDistributorSourceOrderId());
            boolean keepCurrentQualificationOrder = currentQualificationOrder != null
                && currentQualificationOrder.getDepositPaidTime() != null
                && currentQualificationOrder.getCancelledTime() == null
                && !CarOrderStatus.CANCELED.equals(currentQualificationOrder.getOrderStatus())
                && !CarOrderStatus.SKIPPED.equals(currentQualificationOrder.getOrderStatus());
            role.setIsDistributor(false);
            role.setDistributorStatus(UserRoleDistributorStatus.PENDING);
            role.setDistributorApplyTime(keepCurrentQualificationOrder
                ? (role.getDistributorApplyTime() != null
                    ? role.getDistributorApplyTime() : currentQualificationOrder.getDepositPaidTime())
                : order.getDepositPaidTime());
            role.setDistributorEffectiveAt(null);
            role.setActivatedAt(null);
            role.setDistributorExpireAt(null);
            if (!keepCurrentQualificationOrder) {
                role.setDistributorSourceOrderId(order.getId());
                role.setDistributorContractRecordId(null);
            }
            role.setUpdateBy("deposit-await-authorization-contract");
            if (insert ? !userRoleService.save(role) : !userRoleService.updateById(role)) {
                throw new ServiceException("登记车主分销授权资格失败");
            }
        }
    }

    /** 资格订单切换后，若新资格订单的购车合同已签，异步补建唯一授权合同。 */
    private void prepareDistributorAuthorizationForQualificationOrder(BusinessOutbox event) {
        JsonNode payload = read(event);
        Long orderId = payload.path("orderId").asLong(0L);
        Long ownerUserId = payload.path("ownerUserId").asLong(0L);
        if (orderId <= 0L || ownerUserId <= 0L) return;

        DistUserRole role = userRoleService.getById(ownerUserId);
        if (role == null || !Objects.equals(role.getDistributorSourceOrderId(), orderId)) return;
        CarOrder order = orderMapper.selectById(orderId);
        if (!isActiveOrder(order) || order.getDepositPaidTime() == null) return;

        boolean purchaseContractSigned = contractSignRecordService.count(
            new LambdaQueryWrapper<DistContractSignRecord>()
                .eq(DistContractSignRecord::getUserId, ownerUserId)
                .eq(DistContractSignRecord::getContractType, ContractType.CAR_PURCHASE)
                .eq(DistContractSignRecord::getBizType, ContractBizType.CAR_ORDER)
                .eq(DistContractSignRecord::getBizId, orderId)
                .eq(DistContractSignRecord::getContractStatus, ContractStatus.SIGNED)) > 0;
        if (purchaseContractSigned) {
            contractSignRecordService.prepareDistributorAuthorizationContract(ownerUserId, orderId);
        }
    }

    /** 购车合同签成后创建授权合同；授权合同签成后才真正开通推广和收益权限。 */
    private void advanceDistributorAuthorizationContract(BusinessOutbox event) {
        JsonNode payload = read(event);
        String contractType = payload.path("contractType").asText();
        if (!"car_purchase".equals(contractType) && !"distributor_authorization".equals(contractType)) {
            return;
        }
        Long orderId = payload.path("bizId").asLong();
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            return;
        }
        Long ownerUserId = order.getCustomerUserId() == null ? order.getUserId() : order.getCustomerUserId();
        if ("car_purchase".equals(contractType)) {
            DistUserRole role = userRoleService.getById(ownerUserId);
            Long qualificationOrderId = role == null ? null : role.getDistributorSourceOrderId();
            // 每个车主只为当前资格订单生成授权合同，其他购车订单签约事件不再各自下发一份。
            if (qualificationOrderId == null || !qualificationOrderId.equals(orderId)) {
                return;
            }
            contractSignRecordService.prepareDistributorAuthorizationContract(ownerUserId, qualificationOrderId);
            return;
        }
        activateDistributorAfterAuthorization(ownerUserId, order, payload.path("contractRecordId").asLong());
    }

    private void activateDistributorAfterAuthorization(Long ownerUserId, CarOrder order, Long contractRecordId) {
        if (ownerUserId == null || order == null || order.getContractSignedTime() == null
            || CarOrderStatus.CANCELED.equals(order.getOrderStatus())) {
            throw new ServiceException("购车业务条件已失效，不能开通分销权益");
        }
        DistUserRole role = userRoleService.getById(ownerUserId);
        boolean insert = role == null;
        if (insert) {
            role = new DistUserRole();
            role.setUserId(ownerUserId);
            role.setMgrTargetCount(configuredManagerTarget());
        }
        // 已生效且没有合同关联的是改造前的历史分销商；保留其权益及原资格来源。
        boolean grandfathered = UserRoleDistributorStatus.EFFECTIVE.equals(role.getDistributorStatus())
            && Boolean.TRUE.equals(role.getIsDistributor()) && role.getDistributorContractRecordId() == null;
        if (!grandfathered) {
            role.setIsDistributor(true);
            role.setDistributorStatus(UserRoleDistributorStatus.EFFECTIVE);
            role.setDistributorApplyTime(role.getDistributorApplyTime() == null
                ? LocalDateTime.now() : role.getDistributorApplyTime());
            role.setDistributorEffectiveAt(LocalDateTime.now());
            role.setActivatedAt(LocalDateTime.now());
            role.setDistributorExpireAt(null);
            role.setDistributorSourceOrderId(order.getId());
            role.setDistributorContractRecordId(contractRecordId);
            ownerReferralV2RuleService.applyQualificationSnapshot(role);
        }
        role.setUpdateBy("distributor-authorization-contract");
        if (insert ? !userRoleService.save(role) : !userRoleService.updateById(role)) {
            throw new ServiceException("分销授权合同签署后开通权益失败");
        }
        promotionCodeService.assignOwnerCodeIfMissing(ownerUserId);
    }

    private void compensateDistributorQualification(CarOrder refundedOrder) {
        Long ownerUserId = refundedOrder.getCustomerUserId() == null
            ? refundedOrder.getUserId() : refundedOrder.getCustomerUserId();
        DistUserRole role = userRoleService.getById(ownerUserId);
        if (role == null || !Objects.equals(role.getDistributorSourceOrderId(), refundedOrder.getId())) {
            return;
        }
        // 改造前已经生效且未绑定新授权合同的分销商属于历史权益，退款补偿不得自动回收。
        if (UserRoleDistributorStatus.EFFECTIVE.equals(role.getDistributorStatus())
            && Boolean.TRUE.equals(role.getIsDistributor()) && role.getDistributorContractRecordId() == null) {
            return;
        }
        CarOrder replacement = orderMapper.selectOne(
            new LambdaQueryWrapper<CarOrder>()
                .and(query -> query.eq(CarOrder::getCustomerUserId, ownerUserId)
                    .or().eq(CarOrder::getUserId, ownerUserId))
                .ne(CarOrder::getId, refundedOrder.getId())
                .isNotNull(CarOrder::getDepositPaidTime)
                .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
                .orderByAsc(CarOrder::getDepositPaidTime)
                .last("LIMIT 1"), false);
        if (replacement != null) {
            role.setIsDistributor(false);
            role.setDistributorStatus(UserRoleDistributorStatus.PENDING);
            role.setDistributorSourceOrderId(replacement.getId());
            role.setDistributorEffectiveAt(null);
            role.setDistributorContractRecordId(null);
            role.setDistributorExpireAt(null);
            promotionCodeService.revokeOwnerCode(ownerUserId);
        } else {
            role.setIsDistributor(false);
            role.setDistributorStatus(UserRoleDistributorStatus.EXPIRED);
            role.setDistributorExpireAt(LocalDateTime.now());
            role.setDistributorContractRecordId(null);
            promotionCodeService.revokeOwnerCode(ownerUserId);
        }
        role.setUpdateBy("deposit-refund-compensation");
        if (!userRoleService.updateById(role)) {
            throw new ServiceException("分销资格退款补偿失败");
        }
        if (replacement != null) {
            outboxService.append("car_order", replacement.getId(),
                "DISTRIBUTOR_AUTHORIZATION_PREPARE_REQUESTED",
                "DISTRIBUTOR_AUTHORIZATION_PREPARE:" + ownerUserId + ":" + replacement.getId(),
                Map.of("ownerUserId", ownerUserId, "orderId", replacement.getId()));
        }
    }

    private void createStoreContractReward(BusinessOutbox event) {
        JsonNode payload = read(event);
        if (!"store_cooperation".equals(payload.path("contractType").asText())) {
            return;
        }
        long storeId = payload.path("bizId").asLong(0L);
        long contractRecordId = payload.path("contractRecordId").asLong(
            event.getAggregateId() == null ? 0L : event.getAggregateId());
        if (storeId <= 0L || contractRecordId <= 0L) {
            throw new ServiceException("门店合作合同签署事件缺少门店或合同记录");
        }
        if (!createStoreContractReward(storeId)) {
            return;
        }
        // CONTRACT_SIGNED 的 aggregateId 是合同记录 ID，不能让投影消费者按该 ID 查门店收益。
        // 奖励与此事件在同一事务提交后，再用门店聚合的稳定幂等事件刷新受益人汇总。
        outboxService.append("store", storeId, "INCOME_PROJECTION_REFRESH_REQUESTED",
            "INCOME_PROJECTION_REFRESH:store:" + storeId + ":CONTRACT_SIGNED:" + contractRecordId,
            java.util.Map.of("storeId", storeId, "sourceContractRecordId", contractRecordId,
                "sourceEventType", "CONTRACT_SIGNED"));
    }

    /** 门店签约事件和历史补偿事件共用同一奖励入口，收益业务号继续承担最终幂等约束。 */
    private boolean createStoreContractReward(Long storeId) {
        DistStore newStore = storeService.getById(storeId);
        if (newStore == null || !"signed".equalsIgnoreCase(newStore.getContractStatus())) {
            return false;
        }
        // 区域晋升与“是否存在推荐人”无关；所有已签门店都必须进入地址/区县控制口径。
        regionQualificationService.evaluateProvinceByStore(storeId);
        createProvinceNewStoreReward(newStore);
        if (newStore.getReferrerUserId() == null) {
            return true;
        }
        DistReferralRecord record = newStore.getReferralRecordId() == null
            ? null : referralRecordService.getById(newStore.getReferralRecordId());
        if (record == null) {
            throw new ServiceException("已签约门店缺少荐店记录，请先完成数据核查");
        }
        String expectedBusinessNo = "STORE-REFERRAL:" + newStore.getId();
        if (!"store".equals(record.getReferralType())
            || !Objects.equals(newStore.getId(), record.getRefereeStoreId())
            || !Objects.equals(newStore.getUserId(), record.getRefereeUserId())
            || !Objects.equals(newStore.getReferrerUserId(), record.getReferrerId())
            || !expectedBusinessNo.equals(record.getBusinessNo())) {
            // 不一致通常意味着历史脏数据或系统字段被篡改。抛错可保留 Outbox 重试/死信线索，禁止错误发奖。
            throw new ServiceException("荐店记录与已签约门店的推荐关系不一致，请人工核查");
        }
        // 正常重复事件无需重新解析历史规则快照；只有“已标记发奖但收益明细缺失”时才进入补偿分支。
        if (Integer.valueOf(1).equals(record.getBonusPaid())
            && incomeDetailService.count(new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .eq(DistReferralIncomeDetail::getReferralRecordId, record.getId())
                .eq(DistReferralIncomeDetail::getBusinessType, "store_referral")) > 0) {
            return true;
        }
        DistUser referrer = userService.getById(newStore.getReferrerUserId());
        DistUserRoleType referralRole = resolveStoreReferrerRole(record);
        if (referrer == null || referrer.getRoleType() != referralRole) {
            // 奖励档位必须以推荐发生时冻结的角色为准；角色被修改后禁止按当前角色重新定价。
            throw new ServiceException("荐店推荐人的当前角色与规则快照不一致，请人工核查");
        }
        boolean storeToStore = referralRole == DistUserRoleType.STORE;
        var config = ruleConfigService.getConfig();
        long amount = storeToStore
            ? configured(config.getStoreStoreRewardCents(), STORE_STORE_REWARD_CENTS)
            : configured(config.getDistributorStoreRewardCents(), SALESMAN_STORE_REWARD_CENTS);
        String type = storeToStore ? "store_referral_30000" : "store_referral_10000";
        // 补偿时优先使用推荐记录已冻结的金额，避免规则配置变化后重算历史奖励。
        if (record.getTotalBonusCents() != null && record.getTotalBonusCents() > 0L) {
            amount = record.getTotalBonusCents();
        }
        String sourceRole = referralRole.getCode();
        String configSource = storeToStore ? "storeStoreRewardCents" : "distributorStoreRewardCents";
        if (!Integer.valueOf(1).equals(record.getBonusPaid())) {
            record.setStoreSigned(1);
            record.setStoreSignedTime(newStore.getSignedTime());
            record.setTotalBonusCents(amount);
            record.setBonusPaid(1);
            record.setPaidAt(newStore.getSignedTime());
            record.setStatus("completed");
            record.setSettleStatus("available");
        }
        createIncome(newStore.getReferrerUserId(), record, type, "store_referral",
            record.getBusinessNo() + ":" + type, amount, "available",
            newStore.getSignedTime(), newStore.getUserId(), sourceRole,
            "{\"version\":\"store_referral_reward_v2\",\"amountCents\":" + amount
                + ",\"configSource\":\"" + configSource + "\",\"referrerRole\":\""
                + sourceRole + "\"}");
        // createIncome 会把最新流水主键回写到记录对象，必须在其后更新荐店记录才能持久化该关联。
        if (!referralRecordService.updateById(record)) {
            throw new ServiceException("更新荐店奖励状态失败");
        }
        return true;
    }

    private DistUserRoleType resolveStoreReferrerRole(DistReferralRecord record) {
        try {
            JsonNode snapshot = objectMapper.readTree(record.getRuleSnapshot());
            String roleCode = snapshot.path("referrerRole").asText();
            return switch (roleCode) {
                case "owner" -> DistUserRoleType.OWNER;
                case "salesman" -> DistUserRoleType.SALESMAN;
                case "store" -> DistUserRoleType.STORE;
                default -> throw new ServiceException("荐店规则快照缺少有效的推荐人角色，请人工核查");
            };
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ServiceException("荐店规则快照无法解析，请人工核查");
        }
    }

    private void prepareStoreCooperationContract(BusinessOutbox event) {
        JsonNode payload = read(event);
        Long storeId = payload.path("storeId").asLong(event.getAggregateId());
        Long userId = payload.path("userId").asLong(0L);
        if (storeId == null || storeId <= 0 || userId <= 0) {
            return;
        }
        // 后台创建门店时若已上传线下签约证明，证明本身应进入人工审核，不能再被账号启用事件推进到电子签待签署。
        // 保留 store 为空时的旧兼容行为，便于历史事件在门店查询暂不可用时继续走原合同准备流程。
        DistStore store = storeService.getById(storeId);
        if (store != null && hasPendingOfflineProof(store)) {
            return;
        }
        contractSignRecordService.prepareStoreCooperationContract(userId, storeId);
    }

    private boolean hasPendingOfflineProof(DistStore store) {
        String status = store.getContractStatus();
        return store.getContractUrl() != null && !store.getContractUrl().isBlank()
            && ("pending".equalsIgnoreCase(status)
                || "pending_sign".equalsIgnoreCase(status)
                || "rejected".equalsIgnoreCase(status));
    }

    /**
     * 历史缺失记录补齐后，以当前门店事实决定后续动作：已签约门店补奖，未签约门店仅补合同准备流程。
     * 两条路径都复用正式事件的幂等业务号，不会因定时任务重复执行而重复发放。
     */
    private void reconcileStoreReferral(BusinessOutbox event) {
        JsonNode payload = read(event);
        Long storeId = payload.path("storeId").asLong(event.getAggregateId());
        DistStore store = storeId == null ? null : storeService.getById(storeId);
        if (store == null) {
            return;
        }
        if ("signed".equalsIgnoreCase(store.getContractStatus())) {
            createStoreContractReward(storeId);
            return;
        }
        if (store.getUserId() != null && !hasPendingOfflineProof(store)) {
            contractSignRecordService.prepareStoreCooperationContract(store.getUserId(), storeId);
        }
    }

    /**
     * 省级固定奖与六级省级佣金是两笔兼容收益。受益人来自订单创建快照，
     * 金额在尾款事件固化，交付事件只迁移状态。
     */
    private void createOrReleaseProvinceFixedReward(Long orderId, boolean release) {
        CarOrder order = orderMapper.selectByIdForUpdate(orderId);
        if (!isActiveOrder(order) || order.getFinalPaymentPaidTime() == null
            || order.getContractSignedTime() == null || (release && order.getDeliveredTime() == null)) {
            return;
        }
        DistBusinessAttributionSnapshot snapshot =
            attributionSnapshotService.find("car_order_commission", orderId);
        DistBusinessAttributionSnapshotServiceImpl.AttributionNode province =
            attributionSnapshotService.readNodes(snapshot).stream()
                .filter(node -> IDistBusinessAttributionSnapshotService.LEVEL_PROVINCE
                    .equals(node.getLevelKey()))
                .findFirst().orElse(null);
        if (province == null || !Boolean.TRUE.equals(province.getEligible())
            || province.getBeneficiaryUserId() == null
            || !regionQualificationService.isEffectiveProvince(
                province.getBeneficiaryUserId(), order.getStoreId())) {
            return;
        }
        long amount = provinceFixedRewardCents();
        if (amount == 0L) {
            return;
        }
        String businessNo = "PROVINCE-CAR:" + orderId + ":" + province.getBeneficiaryUserId();
        DistReferralIncomeDetail income = incomeDetailService.getOne(
            new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .eq(DistReferralIncomeDetail::getBusinessNo, businessNo)
                .last("LIMIT 1"), false);
        if (income == null) {
            income = new DistReferralIncomeDetail();
            income.setUserId(province.getBeneficiaryUserId());
            income.setOrderId(orderId);
            income.setStoreId(order.getStoreId());
            income.setIncomeType("province_car_reward");
            income.setBusinessType("regional_reward");
            income.setBusinessNo(businessNo);
            income.setAmountCents(amount);
            income.setIncomeStatus("pending");
            income.setSourceUserId(order.getCustomerUserId());
            income.setSourceRole("car_owner");
            income.setRuleSnapshot("{\"version\":\"province_fixed_v1\",\"attributionSnapshotId\":"
                + (snapshot == null ? "null" : snapshot.getId())
                + ",\"amountCents\":" + amount + "}");
            income.setCreateBy("reward-event");
            incomeDetailService.save(income);
        }
        if (release && order.getDeliveredTime() != null
            && "pending".equals(income.getIncomeStatus())) {
            income.setIncomeStatus("available");
            income.setAvailableTime(order.getDeliveredTime());
            incomeDetailService.updateById(income);
        }
    }

    private long provinceFixedRewardCents() {
        return configured(ruleConfigService.getConfig().getProvinceCarRewardCents(), 50_000L);
    }

    private void createProvinceNewStoreReward(DistStore newStore) {
        Long provinceUserId = newStore.getProvinceAgentId();
        if (provinceUserId == null
            || !regionQualificationService.isEffectiveProvince(provinceUserId, newStore.getId())) {
            return;
        }
        String businessNo = "PROVINCE-NEW-STORE:" + newStore.getId() + ":" + provinceUserId;
        if (incomeDetailService.count(new LambdaQueryWrapper<DistReferralIncomeDetail>()
            .eq(DistReferralIncomeDetail::getBusinessNo, businessNo)) > 0) {
            return;
        }
        long amount = configured(
            ruleConfigService.getConfig().getProvinceNewStoreRewardCents(), 300_000L);
        if (amount == 0L) {
            return;
        }
        DistReferralIncomeDetail income = new DistReferralIncomeDetail();
        income.setUserId(provinceUserId);
        income.setStoreId(newStore.getId());
        income.setIncomeType("province_new_store_reward");
        income.setBusinessType("regional_reward");
        income.setBusinessNo(businessNo);
        income.setAmountCents(amount);
        income.setIncomeStatus("available");
        income.setAvailableTime(newStore.getSignedTime());
        income.setSourceUserId(newStore.getUserId());
        income.setSourceRole("new_store");
        income.setRuleSnapshot("{\"version\":\"province_new_store_v1\",\"amountCents\":"
            + amount + ",\"regionSource\":\"store_address\"}");
        income.setCreateBy("reward-event");
        incomeDetailService.save(income);
    }

    private void createIncome(Long userId, DistReferralRecord record, String incomeType,
                              String businessType, String businessNo, long amount,
                              String status, LocalDateTime availableTime,
                              Long sourceUserId, String sourceRole) {
        createIncome(userId, record, incomeType, businessType, businessNo, amount,
            status, availableTime, sourceUserId, sourceRole,
            "{\"version\":\"reward_event_v1\"}");
    }

    private void createIncome(Long userId, DistReferralRecord record, String incomeType,
                              String businessType, String businessNo, long amount,
                              String status, LocalDateTime availableTime,
                              Long sourceUserId, String sourceRole, String ruleSnapshot) {
        createIncome(userId, record, record == null ? null : record.getOrderId(),
            referralStoreSnapshot(record), incomeType, businessType,
            businessNo, amount, status, availableTime, sourceUserId, sourceRole, ruleSnapshot);
    }

    /** 直推奖励只能使用推广发生时的来源门店，绝不能回退到客户购车门店。 */
    private Long referralStoreSnapshot(DistReferralRecord record) {
        if (record == null) return null;
        return record.getReferrerStoreId();
    }

    private void createIncome(Long userId, DistReferralRecord record, Long orderId, Long storeId,
                              String incomeType, String businessType, String businessNo, long amount,
                              String status, LocalDateTime availableTime,
                              Long sourceUserId, String sourceRole, String ruleSnapshot) {
        DistReferralIncomeDetail existing = incomeDetailService.getOne(
            new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .eq(DistReferralIncomeDetail::getBusinessNo, businessNo)
                .last("LIMIT 1"), false);
        if (existing != null) {
            if (record != null) {
                record.setLastIncomeDetailId(existing.getId());
            }
            return;
        }
        DistReferralIncomeDetail income = new DistReferralIncomeDetail();
        income.setUserId(userId);
        income.setReferralRecordId(record == null ? null : record.getId());
        income.setOrderId(orderId);
        income.setStoreId(storeId);
        income.setIncomeType(incomeType);
        income.setBusinessType(businessType);
        income.setBusinessNo(businessNo);
        income.setAmountCents(amount);
        income.setIncomeStatus(status);
        income.setAvailableTime(availableTime);
        income.setSourceUserId(sourceUserId);
        income.setSourceRole(sourceRole);
        income.setRuleSnapshot(ruleSnapshot);
        income.setCreateBy("reward-event");
        try {
            if (!incomeDetailService.save(income)) {
                throw new ServiceException("创建推荐收益流水失败");
            }
            if (record != null) {
                record.setLastIncomeDetailId(income.getId());
            }
        } catch (DuplicateKeyException duplicate) {
            // 并发消费最终由收益业务号唯一索引裁决；命中唯一键后重新读取，并回写真实流水主键。
            DistReferralIncomeDetail concurrent = incomeDetailService.getOne(
                new LambdaQueryWrapper<DistReferralIncomeDetail>()
                    .eq(DistReferralIncomeDetail::getBusinessNo, businessNo)
                    .last("LIMIT 1"), false);
            if (concurrent == null) {
                throw duplicate;
            }
            if (record != null) {
                record.setLastIncomeDetailId(concurrent.getId());
            }
        }
    }

    private void makeAvailable(String businessNo, LocalDateTime availableAt) {
        DistReferralIncomeDetail income = incomeDetailService.getOne(
            new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .eq(DistReferralIncomeDetail::getBusinessNo, businessNo)
                .last("LIMIT 1"), false);
        if (income == null || !"pending".equals(income.getIncomeStatus())) {
            return;
        }
        income.setIncomeStatus("available");
        income.setAvailableTime(availableAt);
        incomeDetailService.updateById(income);
    }

    /** 固定金额门店/业务员直推使用同一笔订单佣金，不再生成可重复结算的两段推荐现金流水。 */
    private FixedDirectCommission fixedDirectCommission(CarOrder order, DistReferralRecord record) {
        if (order == null || record == null
            || !("store".equals(record.getReferrerRoleSnapshot())
                || "salesman".equals(record.getReferrerRoleSnapshot()))) {
            return null;
        }
        DistBusinessAttributionSnapshot snapshot = attributionSnapshotService.find("car_order_commission", order.getId());
        if (snapshot == null || !"fixed".equals(snapshot.getCommissionMode())) return null;
        if (snapshot.getDirectPromoterUserId() != null
            && !Objects.equals(snapshot.getDirectPromoterUserId(), record.getReferrerId())) {
            throw new ServiceException("荐车记录与订单固定佣金归属快照不一致，请人工核查");
        }
        FixedNewCarCommissionRuleDTO rule = attributionSnapshotService.readFixedCommissionRule(snapshot);
        if (rule == null) return null;
        long amount = "store".equals(record.getReferrerRoleSnapshot())
            ? value(rule.getStoreDirectRewardCents()) : value(rule.getSalesmanDirectRewardCents());
        return new FixedDirectCommission(amount);
    }

    private void syncFixedDirectCommissionRecord(CarOrder order, DistReferralRecord record,
                                                 long amountCents, boolean delivered) {
        boolean alreadySettled = delivered && fixedDirectCommissionAlreadySettled(order.getId(), record.getReferrerId());
        record.setRewardMode("FIXED_COMMISSION");
        record.setTotalBonusCents(amountCents);
        record.setOrderBonusCents(null);
        record.setDeliveryBonusCents(null);
        record.setOrderBonusPaid(0);
        record.setDeliveryBonusPaid(0);
        record.setBonusPaid(alreadySettled ? 1 : 0);
        record.setSettleStatus(alreadySettled ? "settled" : "pending");
        record.setPaidAt(alreadySettled ? LocalDateTime.now() : null);
        if (delivered) {
            record.setStatus("completed");
            record.setDeliveryTime(order.getDeliveredTime());
            record.setMilestoneCounted(1);
        } else if (order.getFinalPaymentPaidTime() != null) {
            record.setStatus("final_payment_paid");
            record.setOrderPaidTime(order.getFinalPaymentPaidTime());
        } else {
            record.setStatus("deposit_paid");
        }
        record.setUpdateBy("fixed-direct-commission");
        referralRecordService.updateById(record);
    }

    private boolean fixedDirectCommissionAlreadySettled(Long orderId, Long beneficiaryUserId) {
        if (financeComplianceService == null || financeLedgerMapper == null || orderId == null || beneficiaryUserId == null) {
            return false;
        }
        return financeComplianceService.listOrderFixedAllocations(orderId).stream()
            .filter(item -> Objects.equals(item.getBeneficiaryUserId(), beneficiaryUserId))
            .filter(item -> "store_direct".equals(item.getBenefitType())
                || "salesman_direct".equals(item.getBenefitType()))
            .map(DistIncomeAllocation::getLedgerId)
            .filter(Objects::nonNull)
            .map(financeLedgerMapper::selectById)
            .filter(Objects::nonNull)
            .anyMatch(item -> "settled".equals(item.getLedgerStatus()));
    }

    /** 清理固定佣金模式下尚未结算的旧双段现金流水；已入账或已被结算单占用的数据留待人工核查。 */
    private boolean cancelOpenDuplicateDirectReferralIncomes(DistReferralRecord record) {
        if (record == null || record.getId() == null) return false;
        boolean reviewRequired = false;
        List<DistReferralIncomeDetail> incomes = incomeDetailService.list(new LambdaQueryWrapper<DistReferralIncomeDetail>()
            .eq(DistReferralIncomeDetail::getReferralRecordId, record.getId())
            .in(DistReferralIncomeDetail::getIncomeType, "car_order_bonus", "car_delivery_bonus")
            .in(DistReferralIncomeDetail::getIncomeStatus, "pending", "available"));
        for (DistReferralIncomeDetail income : incomes) {
            DistFinanceLedger ledger = financeLedgerMapper == null ? null
                : financeLedgerMapper.selectOne(new LambdaQueryWrapper<DistFinanceLedger>()
                    .eq(DistFinanceLedger::getSourceType, "referral_income")
                    .eq(DistFinanceLedger::getSourceId, income.getId())
                    .last("FOR UPDATE"));
            if (ledger != null && (ledger.getSettlementId() != null || ledger.getWithdrawalId() != null
                || Set.of("settling", "settled", "withdrawing", "withdrawn").contains(ledger.getLedgerStatus()))) {
                log.warn("固定佣金模式发现已进入结算或提现的旧推荐收益，保留原流水待核查，orderId={}, referralRecordId={}, incomeId={}, ledgerId={}",
                    income.getOrderId(), record.getId(), income.getId(), ledger.getId());
                reviewRequired = true;
                continue;
            }
            if (ledger != null && !"reversed".equals(ledger.getLedgerStatus())) {
                financeLedgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                    .eq(DistFinanceLedger::getId, ledger.getId())
                    .in(DistFinanceLedger::getLedgerStatus, "pending", "available")
                    .isNull(DistFinanceLedger::getSettlementId)
                    .isNull(DistFinanceLedger::getWithdrawalId)
                    .set(DistFinanceLedger::getLedgerStatus, "reversed")
                    .set(DistFinanceLedger::getReversalReason, "固定新车佣金替代重复的推荐下单/交付奖励")
                    .set(DistFinanceLedger::getReversedBy, "fixed-direct-commission")
                    .set(DistFinanceLedger::getReversedTime, LocalDateTime.now())
                    .set(DistFinanceLedger::getUpdateBy, "fixed-direct-commission"));
            }
            income.setIncomeStatus("reversed");
            income.setReversedTime(LocalDateTime.now());
            income.setUpdateBy("fixed-direct-commission");
            incomeDetailService.updateById(income);
        }
        return reviewRequired;
    }

    private long value(Long amount) {
        return amount == null ? 0L : amount;
    }

    private record FixedDirectCommission(long amountCents) { }

    private String directPromoterRole(DistReferralRecord record) {
        return record == null || record.getReferrerRoleSnapshot() == null
            ? "direct_promoter" : record.getReferrerRoleSnapshot();
    }

    /** 历史记录没有角色快照时保持原车主转介绍流程；新角色直推走统一现金双阶段奖励。 */
    private boolean usesOwnerReferralProgram(DistReferralRecord record) {
        return record == null || record.getReferrerRoleSnapshot() == null
            || DistUserRoleType.OWNER.getCode().equals(record.getReferrerRoleSnapshot());
    }

    /**
     * 以当前未撤销的有效购车推荐记录重算三位不同车主资格。
     * 返回值表示用户仍可签署门店合作协议；已生效员工不因历史订单退款被自动降级，
     * 其劳动关系应进入人工终止流程处理。
     */
    private boolean refreshManagerQualification(Long promoterUserId) {
        if (promoterUserId == null) {
            return false;
        }
        DistUser promoter = userService.getById(promoterUserId);
        if (promoter == null || (promoter.getRoleType() != DistUserRoleType.OWNER
                && promoter.getRoleType() != DistUserRoleType.SALESMAN)) {
            // 门店、代理和管理员即使历史数据中存在推荐记录，也不能进入营销主管资格状态机。
            return false;
        }
        int completed = referralRecordService.countMarketingManagerQualifiedOrders(promoterUserId);
        DistUserRole role = userRoleService.getById(promoterUserId);
        if (role == null) {
            role = new DistUserRole();
            role.setUserId(promoterUserId);
            int target = configuredManagerTarget();
            role.setMgrTargetCount(target);
            role.setMgrStatus(completed >= target ? "qualified" : "not_started");
            role.setMgrOrderCount(completed);
            userRoleService.save(role);
            return completed >= target;
        }
        role.setMgrOrderCount(completed);
        boolean effective = isEffectiveManager(role);
        int target = effective && role.getMgrTargetCount() != null
            ? role.getMgrTargetCount() : configuredManagerTarget();
        if (!effective) role.setMgrTargetCount(target);
        boolean qualified = completed >= target;
        if (!effective) {
            // 达标后可能已经进入待签约或审核流程，新增第 4 单不能把流程状态退回“已达标”。
            // 资格跌破门槛时仍统一回到未达标，退款分支随后会撤销尚未生效的合同。
            String currentStatus = role.getMgrStatus();
            if (!qualified) {
                role.setMgrStatus("not_started");
            } else if (currentStatus == null || currentStatus.isBlank()
                    || "not_started".equals(currentStatus)) {
                role.setMgrStatus("qualified");
            }
        }
        userRoleService.updateManagerQualificationCache(
            promoterUserId, completed, target, effective ? null : role.getMgrStatus());
        return effective || qualified;
    }

    private int configuredManagerTarget() {
        DeliveryRuleConfigDTO config = ruleConfigService.getConfig();
        Integer configured = config == null ? null : config.getManagerTargetOrderCount();
        return configured == null || configured < 1 ? 3 : configured;
    }

    private boolean isEffectiveManager(DistUserRole role) {
        return role != null && Boolean.TRUE.equals(role.getIsMarketingMgr())
            && "effective".equals(role.getMgrStatus())
            && Boolean.TRUE.equals(role.getContractSigned());
    }

    private DistReferralRecord findCarReferral(Long orderId) {
        return referralRecordService.getOne(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getOrderId, orderId)
            .eq(DistReferralRecord::getReferralType, "car")
            .last("LIMIT 1"), false);
    }

    private JsonNode read(BusinessOutbox event) {
        try {
            return objectMapper.readTree(event.getPayloadJson());
        } catch (Exception exception) {
            throw new ServiceException("奖励事件内容不合法");
        }
    }

    private long cents(Long configured, long defaultValue) {
        return configured == null || configured < 0 ? defaultValue : configured;
    }

    /**
     * 新订单优先使用下单时冻结的金额；历史记录没有金额快照时才回退到当前配置。
     * 显式配置为 0 是合法业务口径，不能再用“金额大于 0”判断快照是否存在。
     */
    private long referralRewardCents(DistReferralRecord record, String field,
                                     Long configured, long defaultValue) {
        if (record != null && record.getRuleSnapshot() != null) {
            try {
                JsonNode amount = objectMapper.readTree(record.getRuleSnapshot()).get(field);
                if (amount != null && amount.canConvertToLong()) {
                    long snapshotCents = amount.longValue();
                    if (snapshotCents >= 0L && snapshotCents <= 1_000_000_000L) {
                        return snapshotCents;
                    }
                }
            } catch (Exception ignored) {
                // 兼容历史非 JSON 快照；金额仍按统一配置和默认值解析。
            }
        }
        return cents(configured, defaultValue);
    }

    private long configured(Long value, long defaultValue) {
        long amount = value == null ? defaultValue : value;
        if (amount < 0L || amount > 1_000_000_000L) {
            throw new ServiceException("奖励配置不能为负数且单笔不能超过1000万元");
        }
        return amount;
    }
}
