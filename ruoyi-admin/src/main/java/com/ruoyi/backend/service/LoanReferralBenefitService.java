package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.CarFinanceCase;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarOrderRepaymentRecord;
import com.ruoyi.backend.entity.domain.DistLoanReferralBenefit;
import com.ruoyi.backend.entity.domain.DistLoanSettlementCase;
import com.ruoyi.backend.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistReferralReward;
import com.ruoyi.backend.entity.domain.DistUserRole;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.FinanceRepaymentRegisterDTO;
import com.ruoyi.backend.entity.dto.LoanBenefitPaymentConfirmDTO;
import com.ruoyi.backend.entity.dto.LoanSettlementPaymentDTO;
import com.ruoyi.backend.entity.dto.LoanSettlementQuoteDTO;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.PaymentType;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.CarFinanceCaseMapper;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.CarOrderRepaymentRecordMapper;
import com.ruoyi.backend.mapper.DistLoanReferralBenefitMapper;
import com.ruoyi.backend.mapper.DistLoanSettlementCaseMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistReferralRewardMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.extend.config.S3ObjectStorageProperties;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 车主转介绍V2权益状态机。
 *
 * <p>定金到账时只冻结 CASH 或 LOAN_OFFSET 一种模式。贷款权益在被推荐车辆完成合同、
 * 尾款和交付后才绑定具体期次；金融部登记银行付款后才把期次标记为公司代还。</p>
 */
@Service
@RequiredArgsConstructor
public class LoanReferralBenefitService
    extends ServiceImpl<DistLoanReferralBenefitMapper, DistLoanReferralBenefit> {
    private static final String PERM_LIST = "dist:finance:list";
    private static final String PERM_QUERY = "dist:finance:query";
    private static final String PERM_EDIT = "dist:finance:edit";
    private static final String PERM_AUDIT = "dist:finance:audit";

    public static final String MODE_CASH = "CASH";
    public static final String MODE_LOAN_OFFSET = "LOAN_OFFSET";
    public static final String MODE_CASH_CONVERTED = "CASH_CONVERTED";
    public static final String STATUS_PENDING_DELIVERY = "pending_delivery";
    public static final String STATUS_FINANCE_PENDING = "finance_pending";
    public static final String STATUS_MERGED_SETTLEMENT = "merged_settlement";
    public static final String STATUS_FULFILLED = "fulfilled";
    public static final String STATUS_REVERSED = "reversed";
    private static final String STATUS_CASH_ACTIVE = "cash_active";
    private static final String STATUS_AVAILABLE = "available";
    private static final String STATUS_DEBT = "debt";
    private static final long CASH_TOTAL_CENTS = 500_000L;

    private final DistOrderMapper orderMapper;
    private final CarOrderInfoMapper orderInfoMapper;
    private final CarOrderRepaymentRecordMapper repaymentMapper;
    private final CarFinanceCaseMapper financeCaseMapper;
    private final DistLoanSettlementCaseMapper settlementCaseMapper;
    private final DistReferralRewardMapper referralRewardMapper;
    private final DistUserMapper userMapper;
    private final DistReferralRecordService referralRecordService;
    private final DistReferralIncomeDetailService incomeDetailService;
    private final DistUserRoleService userRoleService;
    private final OwnerReferralV2RuleService ruleService;
    private final ICarFinanceService carFinanceService;
    private final BusinessOutboxService outboxService;
    private final DepartmentTaskScopePolicy departmentTaskScopePolicy;
    private final ObjectStorageService objectStorageService;
    private final S3ObjectStorageProperties objectStorageProperties;

    /** 定金到账时幂等冻结奖励模式，并为贷款模式预留一个“期次数量名额”。 */
    @Transactional(rollbackFor = Exception.class)
    public String freezeRewardMode(Long beneficiaryUserId, CarOrder sourceOrder,
                                   DistReferralRecord referralRecord) {
        if (beneficiaryUserId == null || sourceOrder == null || referralRecord == null) {
            return MODE_CASH;
        }
        if (!ruleService.isV2(sourceOrder.getDepositPaidTime())) {
            return null;
        }
        DistUser beneficiary = userMapper.selectById(beneficiaryUserId);
        if (beneficiary == null || beneficiary.getRoleType() != DistUserRoleType.OWNER) {
            // 业务员、门店和代理继续使用原有收益规则，不进入车主V2状态机。
            return null;
        }
        // 同一车主的并发定金事件串行选择权益模式，防止最后一个可覆盖期次被重复预留。
        DistUserRole role = userRoleService.getOne(new LambdaQueryWrapper<DistUserRole>()
            .eq(DistUserRole::getUserId, beneficiaryUserId).last("FOR UPDATE"), false);
        DistLoanReferralBenefit existing = findV2Benefit(sourceOrder.getId());
        if (existing != null) {
            syncReferralMode(referralRecord, existing.getRewardMode());
            return existing.getRewardMode();
        }

        CarOrder loanOrder = hasReachedSettlementMilestone(beneficiaryUserId)
            ? null : findLoanWithUncoveredCapacity(beneficiaryUserId);
        String mode = loanOrder == null ? MODE_CASH : MODE_LOAN_OFFSET;
        OwnerReferralV2RuleService.RuleSnapshot rule = ruleService.snapshotFor(role);
        DistLoanReferralBenefit benefit = new DistLoanReferralBenefit();
        benefit.setBeneficiaryUserId(beneficiaryUserId);
        benefit.setLoanOrderId(loanOrder == null ? null : loanOrder.getId());
        benefit.setSourceReferralOrderId(sourceOrder.getId());
        benefit.setReferralRecordId(referralRecord.getId());
        benefit.setQualificationOrderId(referralRecord.getQualificationOrderId());
        benefit.setRewardMode(mode);
        benefit.setRuleVersion(rule.version());
        benefit.setBenefitType(MODE_LOAN_OFFSET.equals(mode) ? "monthly_offset" : "cash_reward");
        benefit.setAmountCents(MODE_CASH.equals(mode) ? CASH_TOTAL_CENTS : 0L);
        benefit.setBenefitStatus(MODE_LOAN_OFFSET.equals(mode) ? STATUS_PENDING_DELIVERY : STATUS_CASH_ACTIVE);
        benefit.setMilestoneCounted(0);
        benefit.setDepositPaidTime(sourceOrder.getDepositPaidTime());
        benefit.setAppliedTime(sourceOrder.getDepositPaidTime());
        benefit.setIdempotencyKey("OWNER_REFERRAL_V2:" + sourceOrder.getId());
        benefit.setCreateTime(LocalDateTime.now());
        try {
            save(benefit);
        } catch (DuplicateKeyException duplicate) {
            benefit = findV2Benefit(sourceOrder.getId());
            if (benefit == null) throw duplicate;
            mode = benefit.getRewardMode();
        }
        syncReferralMode(referralRecord, mode);
        return mode;
    }

    /** 兼容旧调用入口；V2走新状态机，切换点前订单继续按原快照处理。 */
    @Transactional(rollbackFor = Exception.class)
    public void onSuccessfulReferral(Long beneficiaryUserId, Long sourceReferralOrderId) {
        CarOrder sourceOrder = orderMapper.selectById(sourceReferralOrderId);
        if (sourceOrder != null && ruleService.isV2(sourceOrder.getDepositPaidTime())) {
            onReferralDelivered(beneficiaryUserId, sourceReferralOrderId);
            return;
        }
        applyLegacySuccessfulReferral(beneficiaryUserId, sourceReferralOrderId);
    }

    /** 被推荐订单履约完成后，将贷款模式权益绑定到最早未还且未占用的期次。 */
    @Transactional(rollbackFor = Exception.class)
    public String onReferralDelivered(Long beneficiaryUserId, Long sourceReferralOrderId) {
        DistLoanReferralBenefit benefit = lockV2Benefit(sourceReferralOrderId);
        if (benefit == null) return null;
        if (!MODE_LOAN_OFFSET.equals(benefit.getRewardMode())) return benefit.getRewardMode();
        if (!STATUS_PENDING_DELIVERY.equals(benefit.getBenefitStatus())) return benefit.getRewardMode();

        CarOrder loanOrder = benefit.getLoanOrderId() == null ? null : orderMapper.selectById(benefit.getLoanOrderId());
        CarOrderRepaymentRecord repayment = isActiveLoan(loanOrder)
            ? findEarliestUnoccupiedRepayment(loanOrder.getId(), benefit.getId()) : null;
        if (repayment == null) {
            convertSettledLoanBenefitToCash(benefit);
            return MODE_CASH_CONVERTED;
        }

        long monthlyAmount = value(repayment.getDueAmountCents());
        if (monthlyAmount <= 0L || !reserveFullPeriod(repayment)) {
            throw new ServiceException("最早可抵扣期次状态已变化，稍后重新核算推荐权益");
        }
        benefit.setRepaymentRecordId(repayment.getId());
        benefit.setAmountCents(monthlyAmount);
        benefit.setBenefitStatus(STATUS_FINANCE_PENDING);
        benefit.setAppliedTime(LocalDateTime.now());
        benefit.setUpdateTime(LocalDateTime.now());
        if (!updateById(benefit)) {
            throw new ServiceException("创建月供代还工单失败");
        }
        outboxService.append("loan_referral_benefit", benefit.getId(),
            "LOAN_REFERRAL_PAYMENT_WORK_CREATED", "LOAN_REFERRAL_PAYMENT_WORK_CREATED:" + benefit.getId(),
            Map.of("benefitId", benefit.getId(), "loanOrderId", benefit.getLoanOrderId(),
                "repaymentRecordId", repayment.getId(), "amountCents", monthlyAmount));
        countMilestoneAndCreateSettlement(benefit);
        return MODE_LOAN_OFFSET;
    }

    /** 金融部付款并上传凭证后，通过既有权威还款登记流程推进贷款汇总。 */
    @Transactional(rollbackFor = Exception.class)
    public void confirmCompanyPayment(LoanBenefitPaymentConfirmDTO dto) {
        DistLoanReferralBenefit benefit = lockBenefit(dto.getBenefitId());
        if (benefit == null) throw new ServiceException("月供代还工单不存在");
        if (!STATUS_FINANCE_PENDING.equals(benefit.getBenefitStatus())) {
            throw new ServiceException("月供代还工单不处于待付款状态");
        }
        assertAccessibleBenefit(benefit, PERM_EDIT);
        String proofObjectKey = validatePaymentProofObjectKey(
            benefit.getLoanOrderId(), dto.getPaymentProofObjectKey());
        LocalDateTime paidTime = normalizePaidTime(dto.getPaidTime(), firstNonNull(
            benefit.getAppliedTime(), benefit.getDepositPaidTime(), benefit.getCreateTime()));
        FinanceRepaymentRegisterDTO register = new FinanceRepaymentRegisterDTO();
        register.setRepaymentRecordId(benefit.getRepaymentRecordId());
        register.setDiscountCents(benefit.getAmountCents());
        // 公司按业务规则代还完整一期合同月供，实付金额以已冻结的工单金额为准。
        register.setActualPaidCents(benefit.getAmountCents());
        register.setRemainingPrincipalCents(dto.getRemainingPrincipalCents());
        register.setPaidTime(paidTime);
        register.setRemark(dto.getRemark() == null ? "公司代还月供" : dto.getRemark());
        carFinanceService.registerCompanyRepayment(register);

        int updated = baseMapper.update(null, new LambdaUpdateWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getId, benefit.getId())
            .eq(DistLoanReferralBenefit::getBenefitStatus, STATUS_FINANCE_PENDING)
            .set(DistLoanReferralBenefit::getBenefitStatus, STATUS_FULFILLED)
            .set(DistLoanReferralBenefit::getPaymentProofObjectKey, proofObjectKey)
            .set(DistLoanReferralBenefit::getRemainingPrincipalCentsAfter, dto.getRemainingPrincipalCents())
            .set(DistLoanReferralBenefit::getHandlerSysUserId, SecurityUtils.getUserId())
            .set(DistLoanReferralBenefit::getFulfilledTime, paidTime)
            .set(DistLoanReferralBenefit::getUpdateTime, LocalDateTime.now()));
        if (updated != 1) throw new ServiceException("月供代还工单已被其他人员处理");
    }

    public List<DistLoanReferralBenefit> listPaymentWorkOrders(String status) {
        LambdaQueryWrapper<DistLoanReferralBenefit> query = new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getRewardMode, MODE_LOAN_OFFSET)
            .in(DistLoanReferralBenefit::getBenefitStatus,
                STATUS_FINANCE_PENDING, STATUS_MERGED_SETTLEMENT, STATUS_FULFILLED)
            .eq(status != null && !status.isBlank(), DistLoanReferralBenefit::getBenefitStatus, status)
            .orderByAsc(DistLoanReferralBenefit::getId);
        applyFinanceOrderScope(query, PERM_LIST);
        applyBenefitHandlerScope(query, PERM_LIST);
        List<DistLoanReferralBenefit> result = list(query);
        // 列表只返回“存在凭证”这一业务事实；对象键必须通过受控预览接口换取短时地址。
        result.forEach(item -> {
            item.setPaymentProofObjectKey(null);
            item.setIdempotencyKey(null);
        });
        return result;
    }

    public List<DistLoanSettlementCase> listSettlementCases(String status) {
        LambdaQueryWrapper<DistLoanSettlementCase> query = new LambdaQueryWrapper<>();
        if ("active".equals(status)) {
            query.in(DistLoanSettlementCase::getSettlementStatus, "pending_quote", "quoted");
        } else if (status != null && !status.isBlank()) {
            query.eq(DistLoanSettlementCase::getSettlementStatus, status);
        }
        applySettlementFinanceOrderScope(query, PERM_LIST);
        applySettlementHandlerScope(query, PERM_LIST);
        List<DistLoanSettlementCase> result = settlementCaseMapper.selectList(
            query.orderByDesc(DistLoanSettlementCase::getId));
        result.forEach(item -> item.setPaymentProofObjectKey(null));
        return result;
    }

    public String getBenefitPaymentProofUrl(Long benefitId) {
        DistLoanReferralBenefit benefit = getById(benefitId);
        if (benefit == null) throw new ServiceException("月供代还工单不存在");
        assertAccessibleBenefit(benefit, PERM_QUERY);
        String objectKey = validatePaymentProofObjectKey(
            benefit.getLoanOrderId(), benefit.getPaymentProofObjectKey());
        return objectStorageService.createPresignedPreviewUrl(
            objectStorageProperties.getPrivateBucket(), objectKey);
    }

    public String getSettlementPaymentProofUrl(Long settlementCaseId) {
        DistLoanSettlementCase settlement = settlementCaseMapper.selectById(settlementCaseId);
        if (settlement == null) throw new ServiceException("贷款结清工单不存在");
        assertAccessibleSettlement(settlement, PERM_QUERY);
        String objectKey = validatePaymentProofObjectKey(
            settlement.getLoanOrderId(), settlement.getPaymentProofObjectKey());
        return objectStorageService.createPresignedPreviewUrl(
            objectStorageProperties.getPrivateBucket(), objectKey);
    }

    public BenefitOverview getBenefitOverview(Long beneficiaryUserId) {
        DistLoanSettlementCase settlement = findSettlementCase(beneficiaryUserId);
        CarOrder loan = hasReachedSettlementMilestone(beneficiaryUserId)
            ? null : findLoanWithUncoveredCapacity(beneficiaryUserId);
        CarOrderInfo info = loan == null ? null : orderInfoMapper.selectById(loan.getId());
        CarFinanceCase financeCase = loan == null ? null : latestFinanceCase(loan.getId());
        int pendingDelivery = Math.toIntExact(count(new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getBeneficiaryUserId, beneficiaryUserId)
            .eq(DistLoanReferralBenefit::getBenefitStatus, STATUS_PENDING_DELIVERY)));
        int financePending = Math.toIntExact(count(new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getBeneficiaryUserId, beneficiaryUserId)
            .eq(DistLoanReferralBenefit::getBenefitStatus, STATUS_FINANCE_PENDING)));
        return new BenefitOverview(
            loan == null ? MODE_CASH : MODE_LOAN_OFFSET,
            loan == null ? null : loan.getId(),
            financeCase == null ? null : financeCase.getInstitutionName(),
            info == null ? null : info.getRemainingPrincipalCents(),
            pendingDelivery,
            financePending,
            Math.toIntExact(validMilestoneCount(beneficiaryUserId)),
            settlement == null ? null : settlement.getId(),
            settlement == null ? null : settlement.getSettlementStatus());
    }

    @Transactional(rollbackFor = Exception.class)
    public void saveSettlementQuote(LoanSettlementQuoteDTO dto) {
        DistLoanSettlementCase settlement = lockSettlement(dto.getSettlementCaseId());
        if (settlement == null) throw new ServiceException("贷款结清工单不存在");
        assertAccessibleSettlement(settlement, PERM_EDIT);
        if (!List.of("pending_quote", "quoted").contains(settlement.getSettlementStatus())) {
            throw new ServiceException("当前贷款结清工单不能登记银行报价");
        }
        if (dto.getQuoteExpiryDate().isBefore(LocalDate.now())) {
            throw new ServiceException("银行结清报价有效期不能早于今天");
        }
        settlement.setBankQuoteCents(dto.getBankQuoteCents());
        settlement.setQuoteExpiryDate(dto.getQuoteExpiryDate());
        settlement.setSettlementStatus("quoted");
        settlement.setQuotedTime(LocalDateTime.now());
        settlement.setHandlerSysUserId(SecurityUtils.getUserId());
        settlement.setUpdateTime(LocalDateTime.now());
        if (settlementCaseMapper.updateById(settlement) != 1) {
            throw new ServiceException("贷款结清工单已变化，请刷新后重试");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void confirmSettlementPayment(LoanSettlementPaymentDTO dto) {
        DistLoanSettlementCase settlement = lockSettlement(dto.getSettlementCaseId());
        if (settlement == null) throw new ServiceException("贷款结清工单不存在");
        CarFinanceCase financeCase = assertAccessibleSettlement(settlement, PERM_AUDIT);
        if (!"quoted".equals(settlement.getSettlementStatus())) {
            throw new ServiceException("请先登记有效的银行结清报价");
        }
        if (settlement.getQuoteExpiryDate() == null || settlement.getQuoteExpiryDate().isBefore(LocalDate.now())) {
            throw new ServiceException("银行结清报价已过期，请重新登记");
        }
        if (settlement.getBankQuoteCents() == null
                || !settlement.getBankQuoteCents().equals(dto.getActualPayoffCents())) {
            throw new ServiceException("实际结清金额必须与当前有效银行报价一致；金额变化时请重新登记报价");
        }
        CarOrderInfo orderInfo = orderInfoMapper.selectById(settlement.getLoanOrderId());
        if (financeCase == null || orderInfo == null) throw new ServiceException("贷款档案不完整，不能结清");
        if (!List.of("funded", "repaying").contains(financeCase.getStatus())) {
            throw new ServiceException("贷款仅可在已放款或还款中状态办理结清");
        }
        if (orderInfo.getRemainingPrincipalCents() == null || orderInfo.getRemainingPrincipalCents() <= 0L
                || "settled".equalsIgnoreCase(orderInfo.getRepaymentStatus())) {
            throw new ServiceException("贷款剩余本金已结清或数据不完整，不能重复办理");
        }
        String proofObjectKey = validatePaymentProofObjectKey(
            settlement.getLoanOrderId(), dto.getPaymentProofObjectKey());
        LocalDateTime paidTime = normalizePaidTime(dto.getPaidTime(), settlement.getQuotedTime());

        // 提前结清不是普通一期还款：关闭所有未执行计划，再一次性同步本金、下一还款日和金融档案状态。
        repaymentMapper.update(null, new LambdaUpdateWrapper<CarOrderRepaymentRecord>()
            .eq(CarOrderRepaymentRecord::getOrderId, settlement.getLoanOrderId())
            .in(CarOrderRepaymentRecord::getStatus, "unpaid", "overdue")
            .set(CarOrderRepaymentRecord::getStatus, "closed")
            .set(CarOrderRepaymentRecord::getDiscountCents, 0L)
            .set(CarOrderRepaymentRecord::getRemark, "满十单贷款结清关闭"));
        int orderInfoUpdated = orderInfoMapper.update(null, new LambdaUpdateWrapper<CarOrderInfo>()
            .eq(CarOrderInfo::getOrderId, settlement.getLoanOrderId())
            .eq(CarOrderInfo::getRemainingPrincipalCents, orderInfo.getRemainingPrincipalCents())
            .ne(CarOrderInfo::getRepaymentStatus, "settled")
            .set(CarOrderInfo::getRemainingPrincipalCents, 0L)
            .set(CarOrderInfo::getNextPaymentDate, null)
            .set(CarOrderInfo::getRepaymentStatus, "settled"));
        if (orderInfoUpdated != 1) {
            throw new ServiceException("贷款本金或还款状态已变化，请刷新后重试");
        }
        int financeUpdated = financeCaseMapper.update(null, new LambdaUpdateWrapper<CarFinanceCase>()
            .eq(CarFinanceCase::getId, financeCase.getId())
            .eq(CarFinanceCase::getStatus, financeCase.getStatus())
            .in(CarFinanceCase::getStatus, "funded", "repaying")
            .set(CarFinanceCase::getStatus, "settled")
            .set(CarFinanceCase::getUpdateBy, SecurityUtils.getUsername()));
        if (financeUpdated != 1) {
            throw new ServiceException("贷款档案已被其他人员结清，请刷新工单");
        }

        settlement.setActualPayoffCents(dto.getActualPayoffCents());
        settlement.setPaymentProofObjectKey(proofObjectKey);
        settlement.setPaidTime(paidTime);
        settlement.setHandlerSysUserId(SecurityUtils.getUserId());
        settlement.setSettlementStatus("payment_confirmed");
        settlement.setUpdateTime(LocalDateTime.now());
        if (settlementCaseMapper.updateById(settlement) != 1) {
            throw new ServiceException("贷款结清工单状态已变化，请刷新后重试");
        }
        baseMapper.update(null, new LambdaUpdateWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getLoanOrderId, settlement.getLoanOrderId())
            .eq(DistLoanReferralBenefit::getBenefitStatus, STATUS_MERGED_SETTLEMENT)
            .set(DistLoanReferralBenefit::getBenefitStatus, "settlement_fulfilled")
            .set(DistLoanReferralBenefit::getFulfilledTime, paidTime)
            .set(DistLoanReferralBenefit::getUpdateTime, LocalDateTime.now()));
        outboxService.append("loan_settlement", settlement.getId(), "LOAN_SETTLEMENT_PAID",
            "LOAN_SETTLEMENT_PAID:" + settlement.getId(),
            Map.of("settlementCaseId", settlement.getId(), "loanOrderId", settlement.getLoanOrderId(),
                "actualPayoffCents", dto.getActualPayoffCents()));
    }

    /** 退款：未执行权益撤销，已执行代还/结清形成追偿，不尝试反向恢复银行贷款。 */
    @Transactional(rollbackFor = Exception.class)
    public void onReferralOrderRefund(Long sourceReferralOrderId) {
        List<DistLoanReferralBenefit> benefits = list(new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getSourceReferralOrderId, sourceReferralOrderId)
            .notIn(DistLoanReferralBenefit::getBenefitStatus, STATUS_REVERSED, STATUS_DEBT)
            .last("FOR UPDATE"));
        for (DistLoanReferralBenefit benefit : benefits) {
            if (benefit.getRewardMode() == null) {
                reverseLegacyBenefit(benefit, sourceReferralOrderId);
                continue;
            }
            if (STATUS_FINANCE_PENDING.equals(benefit.getBenefitStatus())) {
                removeReservedDiscount(benefit);
                markReversed(benefit, sourceReferralOrderId);
            } else if (List.of(STATUS_PENDING_DELIVERY, STATUS_CASH_ACTIVE, STATUS_AVAILABLE,
                    STATUS_MERGED_SETTLEMENT).contains(benefit.getBenefitStatus())) {
                markReversed(benefit, sourceReferralOrderId);
            } else if (STATUS_FULFILLED.equals(benefit.getBenefitStatus())) {
                createDebt(benefit, sourceReferralOrderId, value(benefit.getAmountCents()), "company_payment_recovery");
                benefit.setBenefitStatus(STATUS_DEBT);
                benefit.setReversalSourceOrderId(sourceReferralOrderId);
                benefit.setReversedTime(LocalDateTime.now());
                updateById(benefit);
            } else if ("settlement_fulfilled".equals(benefit.getBenefitStatus())) {
                // 结清付款覆盖整笔剩余贷款。退款后按结清实付额统一追偿，
                // 不能再按被合并的单期权益重复创建公司代还追偿。
                markReversed(benefit, sourceReferralOrderId);
            }
        }
        reconcileSettlementAfterRefund(sourceReferralOrderId, benefits);
    }

    public DistLoanReferralBenefit findV2Benefit(Long sourceReferralOrderId) {
        return getOne(new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getSourceReferralOrderId, sourceReferralOrderId)
            .eq(DistLoanReferralBenefit::getRuleVersion, OwnerReferralV2RuleService.RULE_VERSION)
            .orderByDesc(DistLoanReferralBenefit::getId)
            .last("LIMIT 1"), false);
    }

    public DistLoanSettlementCase findSettlementCase(Long beneficiaryUserId) {
        return settlementCaseMapper.selectOne(new LambdaQueryWrapper<DistLoanSettlementCase>()
            .eq(DistLoanSettlementCase::getBeneficiaryUserId, beneficiaryUserId)
            .orderByDesc(DistLoanSettlementCase::getId)
            .last("LIMIT 1"), false);
    }

    private void countMilestoneAndCreateSettlement(DistLoanReferralBenefit benefit) {
        // 不同推荐订单可能同时完成交付。必须先锁同一分销商的资格行再“标记+计数”，
        // 否则第9、10单两个事务都可能看不到对方尚未提交的计数，最终漏建结清工单。
        DistUserRole role = userRoleService.getOne(new LambdaQueryWrapper<DistUserRole>()
            .eq(DistUserRole::getUserId, benefit.getBeneficiaryUserId())
            .last("FOR UPDATE"), false);
        OwnerReferralV2RuleService.RuleSnapshot rule = ruleService.snapshotFor(role);
        CarOrder sourceOrder = orderMapper.selectById(benefit.getSourceReferralOrderId());
        // “36 个月内完成 10 个有效订单”以订单真正满足合同、尾款和交付的时间为准，
        // 不能让窗口期内仅付定金、窗口期外才交付的订单继续计入里程碑。
        LocalDateTime qualifiedTime = sourceOrder == null ? null : sourceOrder.getDeliveredTime();
        boolean withinWindow = role != null && role.getDistributorEffectiveAt() != null
            && qualifiedTime != null
            && !qualifiedTime.isAfter(role.getDistributorEffectiveAt().plusMonths(rule.windowMonths()));
        CarOrderInfo loanInfo = orderInfoMapper.selectById(benefit.getLoanOrderId());
        boolean priceEligible = loanInfo != null && value(loanInfo.getCarPriceCents()) <= rule.carPriceLimitCents();
        if (!withinWindow || !priceEligible || Integer.valueOf(1).equals(benefit.getMilestoneCounted())) return;
        int milestoneMarked = baseMapper.update(null, new LambdaUpdateWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getId, benefit.getId())
            .eq(DistLoanReferralBenefit::getMilestoneCounted, 0)
            .set(DistLoanReferralBenefit::getMilestoneCounted, 1));
        // 同一个交付事件可能由回调重试或 Outbox 补偿并发触发。只有 CAS 成功的事务
        // 才能继续统计第 10 单并创建结清工单，避免两个线程同时推进里程碑。
        if (milestoneMarked != 1) return;
        benefit.setMilestoneCounted(1);
        long validCount = validMilestoneCount(benefit.getBeneficiaryUserId());
        if (validCount < rule.milestoneTarget() || legacyMilestoneAlreadyClaimed(benefit.getBeneficiaryUserId())) return;
        createOrReopenSettlement(benefit, rule, validCount);
    }

    private void createOrReopenSettlement(DistLoanReferralBenefit trigger,
                                          OwnerReferralV2RuleService.RuleSnapshot rule,
                                          long validCount) {
        DistLoanSettlementCase settlement = findSettlementCase(trigger.getBeneficiaryUserId());
        if (settlement != null && !"cancelled".equals(settlement.getSettlementStatus())) return;
        if (settlement == null) {
            settlement = new DistLoanSettlementCase();
            settlement.setBeneficiaryUserId(trigger.getBeneficiaryUserId());
            settlement.setCreateTime(LocalDateTime.now());
        }
        settlement.setLoanOrderId(trigger.getLoanOrderId());
        settlement.setTriggerSourceOrderId(trigger.getSourceReferralOrderId());
        settlement.setQualificationOrderId(trigger.getQualificationOrderId());
        settlement.setRuleVersion(rule.version());
        settlement.setValidReferralCount((int) Math.min(Integer.MAX_VALUE, validCount));
        settlement.setTargetReferralCount(rule.milestoneTarget());
        settlement.setWindowMonths(rule.windowMonths());
        settlement.setCarPriceLimitCents(rule.carPriceLimitCents());
        settlement.setSettlementStatus("pending_quote");
        settlement.setReachedTime(LocalDateTime.now());
        settlement.setCancelledTime(null);
        settlement.setUpdateTime(LocalDateTime.now());
        if (settlement.getId() == null) {
            try {
                settlementCaseMapper.insert(settlement);
            } catch (DuplicateKeyException duplicate) {
                settlement = findSettlementCase(trigger.getBeneficiaryUserId());
                if (settlement == null) throw duplicate;
                return;
            }
        } else {
            settlementCaseMapper.updateById(settlement);
        }
        mergePendingMonthlyWork(settlement);
        outboxService.append("loan_settlement", settlement.getId(), "LOAN_SETTLEMENT_WORK_CREATED",
            "LOAN_SETTLEMENT_WORK_CREATED:" + settlement.getId() + ":" + settlement.getReachedTime(),
            Map.of("settlementCaseId", settlement.getId(), "beneficiaryUserId", settlement.getBeneficiaryUserId(),
                "loanOrderId", settlement.getLoanOrderId(), "validReferralCount", validCount));
    }

    private void mergePendingMonthlyWork(DistLoanSettlementCase settlement) {
        List<DistLoanReferralBenefit> pending = list(new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getLoanOrderId, settlement.getLoanOrderId())
            .eq(DistLoanReferralBenefit::getBenefitStatus, STATUS_FINANCE_PENDING)
            .last("FOR UPDATE"));
        for (DistLoanReferralBenefit benefit : pending) {
            removeReservedDiscount(benefit);
            benefit.setBenefitStatus(STATUS_MERGED_SETTLEMENT);
            benefit.setUpdateTime(LocalDateTime.now());
            updateById(benefit);
        }
    }

    private void reconcileSettlementAfterRefund(Long sourceOrderId, List<DistLoanReferralBenefit> reversedBenefits) {
        if (reversedBenefits.isEmpty()) return;
        Long beneficiary = reversedBenefits.get(0).getBeneficiaryUserId();
        // 同一车主可能由不同来源订单并发触发退款；锁住唯一结清工单，保证状态转换与追偿创建在同一事务内串行化。
        DistLoanSettlementCase settlement = lockSettlementByBeneficiary(beneficiary);
        if (settlement == null || "cancelled".equals(settlement.getSettlementStatus())) return;
        OwnerReferralV2RuleService.RuleSnapshot rule = ruleService.snapshotFor(userRoleService.getById(beneficiary));
        if (validMilestoneCount(beneficiary) >= rule.milestoneTarget()) return;
        if ("recovery".equals(settlement.getSettlementStatus())) {
            // 整笔贷款结清追偿只创建一次，后续其他来源订单退款不能重复追偿同一笔银行付款。
            return;
        }
        if ("payment_confirmed".equals(settlement.getSettlementStatus())) {
            int updated = settlementCaseMapper.update(null, new LambdaUpdateWrapper<DistLoanSettlementCase>()
                .eq(DistLoanSettlementCase::getId, settlement.getId())
                .eq(DistLoanSettlementCase::getSettlementStatus, "payment_confirmed")
                .set(DistLoanSettlementCase::getSettlementStatus, "recovery")
                .set(DistLoanSettlementCase::getUpdateTime, LocalDateTime.now()));
            if (updated != 1) return;
            DistLoanReferralBenefit source = reversedBenefits.get(0);
            createDebt(source, sourceOrderId, value(settlement.getActualPayoffCents()),
                "loan_settlement_recovery", "LOAN_SETTLEMENT_RECOVERY:" + settlement.getId());
            return;
        }
        settlement.setSettlementStatus("cancelled");
        settlement.setCancelledTime(LocalDateTime.now());
        settlement.setUpdateTime(LocalDateTime.now());
        settlementCaseMapper.updateById(settlement);
        restoreMergedMonthlyWork(settlement.getLoanOrderId());
    }

    private void restoreMergedMonthlyWork(Long loanOrderId) {
        List<DistLoanReferralBenefit> merged = list(new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getLoanOrderId, loanOrderId)
            .eq(DistLoanReferralBenefit::getBenefitStatus, STATUS_MERGED_SETTLEMENT)
            .orderByAsc(DistLoanReferralBenefit::getId));
        for (DistLoanReferralBenefit benefit : merged) {
            CarOrderRepaymentRecord repayment = benefit.getRepaymentRecordId() == null
                ? null : repaymentMapper.selectById(benefit.getRepaymentRecordId());
            if (repayment == null || "paid".equals(repayment.getStatus()) || "closed".equals(repayment.getStatus())) {
                repayment = findEarliestUnoccupiedRepayment(loanOrderId, benefit.getId());
            }
            if (repayment == null) {
                convertSettledLoanBenefitToCash(benefit);
                continue;
            }
            if (!reserveFullPeriod(repayment)) throw new ServiceException("恢复月供代还工单时期次状态已变化");
            benefit.setRepaymentRecordId(repayment.getId());
            benefit.setAmountCents(repayment.getDueAmountCents());
            benefit.setBenefitStatus(STATUS_FINANCE_PENDING);
            benefit.setUpdateTime(LocalDateTime.now());
            updateById(benefit);
        }
    }

    private CarOrder findLoanWithUncoveredCapacity(Long userId) {
        List<CarOrder> candidates = orderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
            .and(query -> query.eq(CarOrder::getCustomerUserId, userId)
                .or().eq(CarOrder::getUserId, userId))
            .eq(CarOrder::getPaymentType, PaymentType.LOAN)
            .isNotNull(CarOrder::getDeliveredTime)
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED));
        List<LoanCandidate> available = new ArrayList<>();
        for (CarOrder order : candidates) {
            if (!isActiveLoan(order)) continue;
            List<CarOrderRepaymentRecord> unpaid = unpaidRecords(order.getId());
            long reserved = count(new LambdaQueryWrapper<DistLoanReferralBenefit>()
                .eq(DistLoanReferralBenefit::getLoanOrderId, order.getId())
                .eq(DistLoanReferralBenefit::getRewardMode, MODE_LOAN_OFFSET)
                .in(DistLoanReferralBenefit::getBenefitStatus, STATUS_PENDING_DELIVERY,
                    STATUS_FINANCE_PENDING, STATUS_MERGED_SETTLEMENT));
            if (unpaid.size() > reserved) {
                LocalDate nearest = unpaid.stream().map(CarOrderRepaymentRecord::getDueDate)
                    .filter(Objects::nonNull).min(LocalDate::compareTo).orElse(LocalDate.MAX);
                available.add(new LoanCandidate(order, nearest));
            }
        }
        return available.stream().min(Comparator.comparing(LoanCandidate::nearestDue)
            .thenComparing(candidate -> candidate.order().getId())).map(LoanCandidate::order).orElse(null);
    }

    private boolean isActiveLoan(CarOrder order) {
        if (order == null || !PaymentType.LOAN.equals(order.getPaymentType()) || order.getDeliveredTime() == null) return false;
        CarOrderInfo info = orderInfoMapper.selectById(order.getId());
        if (info == null || value(info.getRemainingPrincipalCents()) <= 0L
                || "settled".equalsIgnoreCase(info.getRepaymentStatus())) return false;
        CarFinanceCase financeCase = latestFinanceCase(order.getId());
        return financeCase != null && List.of("funded", "repaying").contains(financeCase.getStatus());
    }

    private List<CarOrderRepaymentRecord> unpaidRecords(Long loanOrderId) {
        return repaymentMapper.selectList(new LambdaQueryWrapper<CarOrderRepaymentRecord>()
            .eq(CarOrderRepaymentRecord::getOrderId, loanOrderId)
            .notIn(CarOrderRepaymentRecord::getStatus, "paid", "closed")
            .gt(CarOrderRepaymentRecord::getDueAmountCents, 0)
            .orderByAsc(CarOrderRepaymentRecord::getDueDate)
            .orderByAsc(CarOrderRepaymentRecord::getPeriodNo));
    }

    private CarOrderRepaymentRecord findEarliestUnoccupiedRepayment(Long loanOrderId, Long currentBenefitId) {
        Set<Long> occupiedIds = new HashSet<>();
        list(new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getLoanOrderId, loanOrderId)
            .ne(currentBenefitId != null, DistLoanReferralBenefit::getId, currentBenefitId)
            .isNotNull(DistLoanReferralBenefit::getRepaymentRecordId)
            .in(DistLoanReferralBenefit::getBenefitStatus, STATUS_FINANCE_PENDING,
                STATUS_MERGED_SETTLEMENT, STATUS_FULFILLED, "settlement_fulfilled"))
            .forEach(item -> occupiedIds.add(item.getRepaymentRecordId()));
        return unpaidRecords(loanOrderId).stream()
            .filter(record -> !occupiedIds.contains(record.getId()))
            .filter(record -> value(record.getDiscountCents()) == 0L)
            .findFirst().orElse(null);
    }

    private boolean reserveFullPeriod(CarOrderRepaymentRecord repayment) {
        Long priorDiscount = repayment.getDiscountCents();
        LambdaUpdateWrapper<CarOrderRepaymentRecord> update = new LambdaUpdateWrapper<CarOrderRepaymentRecord>()
            .eq(CarOrderRepaymentRecord::getId, repayment.getId())
            .notIn(CarOrderRepaymentRecord::getStatus, "paid", "closed")
            .set(CarOrderRepaymentRecord::getDiscountCents, repayment.getDueAmountCents());
        if (priorDiscount == null) update.isNull(CarOrderRepaymentRecord::getDiscountCents);
        else update.eq(CarOrderRepaymentRecord::getDiscountCents, priorDiscount);
        return value(priorDiscount) == 0L && repaymentMapper.update(null, update) == 1;
    }

    private void removeReservedDiscount(DistLoanReferralBenefit benefit) {
        if (benefit.getRepaymentRecordId() == null || value(benefit.getAmountCents()) <= 0L) {
            throw new ServiceException("月供代还工单缺少有效的期次预占信息");
        }
        CarOrderRepaymentRecord repayment = repaymentMapper.selectById(benefit.getRepaymentRecordId());
        if (repayment == null || "paid".equals(repayment.getStatus()) || "closed".equals(repayment.getStatus())) {
            throw new ServiceException("月供代还期次已执行或已关闭，不能直接撤销预占");
        }
        long reservedDiscount = value(repayment.getDiscountCents());
        long benefitAmount = value(benefit.getAmountCents());
        if (reservedDiscount < benefitAmount) {
            throw new ServiceException("月供代还期次预占金额与工单不一致");
        }
        int updated = repaymentMapper.update(null, new LambdaUpdateWrapper<CarOrderRepaymentRecord>()
            .eq(CarOrderRepaymentRecord::getId, repayment.getId())
            .notIn(CarOrderRepaymentRecord::getStatus, "paid", "closed")
            .eq(CarOrderRepaymentRecord::getDiscountCents, repayment.getDiscountCents())
            .set(CarOrderRepaymentRecord::getDiscountCents,
                reservedDiscount - benefitAmount));
        if (updated != 1) {
            throw new ServiceException("月供代还期次状态已变化，不能撤销预占");
        }
    }

    private void convertSettledLoanBenefitToCash(DistLoanReferralBenefit benefit) {
        benefit.setRewardMode(MODE_CASH_CONVERTED);
        benefit.setBenefitType("settled_conversion_cash");
        benefit.setAmountCents(CASH_TOTAL_CENTS);
        benefit.setBenefitStatus(STATUS_AVAILABLE);
        benefit.setFulfilledTime(LocalDateTime.now());
        benefit.setUpdateTime(LocalDateTime.now());
        updateById(benefit);
        createIncome(benefit, benefit.getSourceReferralOrderId(), CASH_TOTAL_CENTS,
            "loan_offset_converted_cash", benefit.getIdempotencyKey() + ":CONVERTED_CASH",
            "{\"version\":\"owner_referral_v2\",\"reason\":\"loan_settled_before_delivery\"}");
        DistReferralRecord record = benefit.getReferralRecordId() == null
            ? null : referralRecordService.getById(benefit.getReferralRecordId());
        if (record != null) {
            record.setOrderBonusCents(0L);
            record.setDeliveryBonusCents(CASH_TOTAL_CENTS);
            record.setTotalBonusCents(CASH_TOTAL_CENTS);
            syncReferralMode(record, MODE_CASH_CONVERTED);
        }
    }

    private boolean hasReachedSettlementMilestone(Long userId) {
        // 旧规则下已经领取过“满十台”权益的用户也只能享受一次里程碑；
        // V2 上线后直接进入现金模式，不能再通过新的推荐订单取得第二次贷款结清。
        if (legacyMilestoneAlreadyClaimed(userId)) return true;
        DistLoanSettlementCase settlement = findSettlementCase(userId);
        return settlement != null && !"cancelled".equals(settlement.getSettlementStatus());
    }

    private long validMilestoneCount(Long userId) {
        return count(new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getBeneficiaryUserId, userId)
            .eq(DistLoanReferralBenefit::getRuleVersion, OwnerReferralV2RuleService.RULE_VERSION)
            .eq(DistLoanReferralBenefit::getMilestoneCounted, 1)
            .in(DistLoanReferralBenefit::getBenefitStatus, STATUS_FINANCE_PENDING,
                STATUS_MERGED_SETTLEMENT, STATUS_FULFILLED, "settlement_fulfilled"));
    }

    private boolean legacyMilestoneAlreadyClaimed(Long userId) {
        DistReferralReward reward = referralRewardMapper.selectById(userId);
        return reward != null && Integer.valueOf(1).equals(reward.getMilestoneClaimed());
    }

    private void syncReferralMode(DistReferralRecord record, String mode) {
        if (record == null || Objects.equals(record.getRewardMode(), mode)) return;
        record.setRewardMode(mode);
        record.setRuleVersion(OwnerReferralV2RuleService.RULE_VERSION);
        record.setRuleSnapshot("{\"source\":\"deposit_paid\",\"version\":\"owner_referral_v2\",\"rewardMode\":\""
            + mode + "\"}");
        referralRecordService.updateById(record);
    }

    private void markReversed(DistLoanReferralBenefit benefit, Long sourceOrderId) {
        benefit.setBenefitStatus(STATUS_REVERSED);
        benefit.setMilestoneCounted(0);
        benefit.setReversalSourceOrderId(sourceOrderId);
        benefit.setReversedTime(LocalDateTime.now());
        benefit.setUpdateTime(LocalDateTime.now());
        updateById(benefit);
    }

    private void createDebt(DistLoanReferralBenefit source, Long refundOrderId, long amount, String type) {
        createDebt(source, refundOrderId, amount, type,
            "REFERRAL_DEBT:" + source.getId() + ":" + refundOrderId + ":" + type);
    }

    /**
     * 创建追偿权益。结清追偿必须传入结清工单级别的固定幂等键，不能把退款来源订单作为唯一维度，
     * 否则同一结清工单的多个来源订单退款会重复生成整笔本金追偿。
     */
    private void createDebt(DistLoanReferralBenefit source, Long refundOrderId, long amount,
                            String type, String idempotencyKey) {
        if (amount <= 0L) return;
        String key = idempotencyKey;
        if (exists(key)) return;
        DistLoanReferralBenefit debt = saveBenefit(source.getBeneficiaryUserId(), source.getLoanOrderId(),
            source.getSourceReferralOrderId(), type, source.getRepaymentRecordId(), amount,
            STATUS_DEBT, key);
        debt.setReversalSourceOrderId(refundOrderId);
        debt.setRuleVersion(source.getRuleVersion());
        debt.setRewardMode(source.getRewardMode());
        updateById(debt);
        createIncome(debt, refundOrderId, -Math.abs(amount), "debt_recovery", key + ":INCOME",
            "{\"version\":\"owner_referral_v2\",\"recoveryType\":\"" + type + "\"}");
    }

    private void createIncome(DistLoanReferralBenefit benefit, Long orderId, long amount,
                              String type, String businessNo, String snapshot) {
        if (incomeDetailService.count(new LambdaQueryWrapper<DistReferralIncomeDetail>()
            .eq(DistReferralIncomeDetail::getBusinessNo, businessNo)) > 0) return;
        DistReferralIncomeDetail income = new DistReferralIncomeDetail();
        income.setUserId(benefit.getBeneficiaryUserId());
        income.setReferralRecordId(benefit.getReferralRecordId());
        income.setOrderId(orderId);
        income.setIncomeType(type);
        income.setBusinessType("loan_referral_benefit");
        income.setBusinessNo(businessNo);
        income.setAmountCents(amount);
        income.setIncomeStatus("available");
        income.setAvailableTime(LocalDateTime.now());
        income.setRuleSnapshot(snapshot);
        income.setCreateBy("loan-referral-event");
        try {
            incomeDetailService.save(income);
        } catch (DuplicateKeyException ignored) {
            // business_no 唯一键保证事件重放不重复入账。
        }
    }

    private DistLoanReferralBenefit lockBenefit(Long id) {
        return getOne(new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getId, id).last("FOR UPDATE"), false);
    }

    private void applyFinanceOrderScope(LambdaQueryWrapper<DistLoanReferralBenefit> query, String permission) {
        Set<Long> orderIds = scopedFinanceOrderIds(permission);
        if (orderIds == null) return;
        if (orderIds.isEmpty()) query.apply("1 = 0");
        else query.in(DistLoanReferralBenefit::getLoanOrderId, orderIds);
    }

    private void applySettlementFinanceOrderScope(LambdaQueryWrapper<DistLoanSettlementCase> query, String permission) {
        Set<Long> orderIds = scopedFinanceOrderIds(permission);
        if (orderIds == null) return;
        if (orderIds.isEmpty()) query.apply("1 = 0");
        else query.in(DistLoanSettlementCase::getLoanOrderId, orderIds);
    }

    /**
     * 子工单已被领取后必须继续按子工单经办人过滤；尚未领取的子工单继承父金融档案的数据范围，
     * 因此保留 handler 为空的记录供有权访问父档案的人员领取。
     */
    private void applyBenefitHandlerScope(LambdaQueryWrapper<DistLoanReferralBenefit> query, String permission) {
        List<Long> handlerIds = departmentTaskScopePolicy.resolveCurrentHandlerIds(permission);
        if (handlerIds == null) return;
        if (handlerIds.isEmpty()) {
            query.apply("1 = 0");
        } else {
            query.and(item -> item.in(DistLoanReferralBenefit::getHandlerSysUserId, handlerIds)
                .or().isNull(DistLoanReferralBenefit::getHandlerSysUserId));
        }
    }

    private void applySettlementHandlerScope(LambdaQueryWrapper<DistLoanSettlementCase> query, String permission) {
        List<Long> handlerIds = departmentTaskScopePolicy.resolveCurrentHandlerIds(permission);
        if (handlerIds == null) return;
        if (handlerIds.isEmpty()) {
            query.apply("1 = 0");
        } else {
            query.and(item -> item.in(DistLoanSettlementCase::getHandlerSysUserId, handlerIds)
                .or().isNull(DistLoanSettlementCase::getHandlerSysUserId));
        }
    }

    /** Resolve the same finance-case scope used by the ordinary finance workbench. */
    private Set<Long> scopedFinanceOrderIds(String permission) {
        List<Long> handlerIds = departmentTaskScopePolicy.resolveCurrentHandlerIds(permission);
        if (handlerIds == null) return null;
        if (handlerIds.isEmpty() && !departmentTaskScopePolicy.canAccessCurrentHandler(null, permission)) {
            return Set.of();
        }
        LambdaQueryWrapper<CarFinanceCase> query = new LambdaQueryWrapper<>();
        if (departmentTaskScopePolicy.canAccessCurrentHandler(null, permission)) {
            if (handlerIds.isEmpty()) {
                query.isNull(CarFinanceCase::getHandlerSysUserId);
            } else {
                query.and(item -> item.in(CarFinanceCase::getHandlerSysUserId, handlerIds)
                    .or().isNull(CarFinanceCase::getHandlerSysUserId));
            }
        } else {
            if (handlerIds.isEmpty()) return Set.of();
            query.in(CarFinanceCase::getHandlerSysUserId, handlerIds);
        }
        return new HashSet<>(financeCaseMapper.selectList(query.select(CarFinanceCase::getOrderId))
            .stream().map(CarFinanceCase::getOrderId).filter(Objects::nonNull).toList());
    }

    private CarFinanceCase requireAccessibleFinanceCase(Long orderId, String permission) {
        CarFinanceCase financeCase = latestFinanceCase(orderId);
        if (financeCase == null || !departmentTaskScopePolicy
            .canAccessCurrentHandler(financeCase.getHandlerSysUserId(), permission)) {
            throw new ServiceException("无权访问该贷款工单");
        }
        return financeCase;
    }

    private CarFinanceCase assertAccessibleBenefit(DistLoanReferralBenefit benefit, String permission) {
        CarFinanceCase financeCase = requireAccessibleFinanceCase(benefit.getLoanOrderId(), permission);
        if (benefit.getHandlerSysUserId() != null
            && !departmentTaskScopePolicy.canAccessCurrentHandler(benefit.getHandlerSysUserId(), permission)) {
            throw new ServiceException("该月供代还工单已由其他经办人处理");
        }
        return financeCase;
    }

    private CarFinanceCase assertAccessibleSettlement(DistLoanSettlementCase settlement, String permission) {
        CarFinanceCase financeCase = requireAccessibleFinanceCase(settlement.getLoanOrderId(), permission);
        if (settlement.getHandlerSysUserId() != null
            && !departmentTaskScopePolicy.canAccessCurrentHandler(settlement.getHandlerSysUserId(), permission)) {
            throw new ServiceException("该结清工单已由其他经办人处理");
        }
        return financeCase;
    }

    private String validatePaymentProofObjectKey(Long orderId, String objectKey) {
        String normalized = objectKey == null ? null : objectKey.trim();
        String prefix = "finance/material/order-" + orderId + "/";
        if (normalized == null || normalized.isEmpty() || !normalized.startsWith(prefix)) {
            throw new ServiceException("付款凭证不属于当前贷款订单");
        }
        if (!objectStorageService.exists(objectStorageProperties.getPrivateBucket(), normalized)) {
            throw new ServiceException("付款凭证对象不存在，请重新上传");
        }
        return normalized;
    }

    private LocalDateTime normalizePaidTime(LocalDateTime requested, LocalDateTime earliest) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime value = requested == null ? now : requested;
        if (value.isAfter(now) || (earliest != null && value.isBefore(earliest))) {
            throw new ServiceException("付款时间必须在业务发生后且不能晚于当前时间");
        }
        return value;
    }

    private LocalDateTime firstNonNull(LocalDateTime first, LocalDateTime second, LocalDateTime third) {
        return first != null ? first : second != null ? second : third;
    }

    private DistLoanReferralBenefit lockV2Benefit(Long sourceReferralOrderId) {
        return getOne(new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getSourceReferralOrderId, sourceReferralOrderId)
            .eq(DistLoanReferralBenefit::getRuleVersion, OwnerReferralV2RuleService.RULE_VERSION)
            .orderByDesc(DistLoanReferralBenefit::getId)
            .last("LIMIT 1 FOR UPDATE"), false);
    }

    private DistLoanSettlementCase lockSettlement(Long id) {
        return settlementCaseMapper.selectOne(new LambdaQueryWrapper<DistLoanSettlementCase>()
            .eq(DistLoanSettlementCase::getId, id).last("FOR UPDATE"), false);
    }

    private DistLoanSettlementCase lockSettlementByBeneficiary(Long beneficiaryUserId) {
        return settlementCaseMapper.selectOne(new LambdaQueryWrapper<DistLoanSettlementCase>()
            .eq(DistLoanSettlementCase::getBeneficiaryUserId, beneficiaryUserId)
            .orderByDesc(DistLoanSettlementCase::getId)
            .last("LIMIT 1 FOR UPDATE"), false);
    }

    private CarFinanceCase latestFinanceCase(Long orderId) {
        return financeCaseMapper.selectOne(new LambdaQueryWrapper<CarFinanceCase>()
            .eq(CarFinanceCase::getOrderId, orderId)
            .orderByDesc(CarFinanceCase::getId).last("LIMIT 1"), false);
    }

    private boolean exists(String key) {
        return count(new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getIdempotencyKey, key)) > 0;
    }

    /* ---------- V1 compatibility: cutover前只修漏事件，不改变既有奖励快照 ---------- */

    private void applyLegacySuccessfulReferral(Long beneficiaryUserId, Long sourceReferralOrderId) {
        if (beneficiaryUserId == null) return;
        long completedCount = completedReferralCount(beneficiaryUserId);
        CarOrder loanOrder = findLegacyOwnLoanOrder(beneficiaryUserId);
        if (loanOrder == null) return;
        if (completedCount == 1) applyLegacyFirstMonth(beneficiaryUserId, loanOrder, sourceReferralOrderId);
        if (completedCount >= 10) applyLegacyTenOrderRefund(beneficiaryUserId, loanOrder, sourceReferralOrderId);
    }

    private void applyLegacyFirstMonth(Long userId, CarOrder loanOrder, Long sourceOrderId) {
        String key = "FIRST_REFERRAL_MONTH:" + userId + ":" + loanOrder.getId();
        if (exists(key)) return;
        CarOrderRepaymentRecord repayment = repaymentMapper.selectOne(
            new LambdaQueryWrapper<CarOrderRepaymentRecord>()
                .eq(CarOrderRepaymentRecord::getOrderId, loanOrder.getId())
                .eq(CarOrderRepaymentRecord::getStatus, "unpaid")
                .orderByAsc(CarOrderRepaymentRecord::getPeriodNo).last("LIMIT 1"), false);
        if (repayment == null || value(repayment.getDueAmountCents()) <= 0L) return;
        long exemption = Math.max(0L, value(repayment.getDueAmountCents()) - value(repayment.getDiscountCents()));
        if (exemption == 0L || !reserveFullPeriod(repayment)) return;
        saveBenefit(userId, loanOrder.getId(), sourceOrderId, "one_month_exemption",
            repayment.getId(), exemption, "applied", key);
    }

    private void applyLegacyTenOrderRefund(Long userId, CarOrder loanOrder, Long sourceOrderId) {
        String key = "TEN_REFERRAL_PAID_REFUND:" + userId + ":" + loanOrder.getId();
        if (exists(key)) return;
        List<CarOrderRepaymentRecord> paid = repaymentMapper.selectList(
            new LambdaQueryWrapper<CarOrderRepaymentRecord>()
                .eq(CarOrderRepaymentRecord::getOrderId, loanOrder.getId())
                .eq(CarOrderRepaymentRecord::getStatus, "paid")
                .isNotNull(CarOrderRepaymentRecord::getPaidTime));
        long amount = paid.stream().mapToLong(item ->
            Math.max(0L, value(item.getDueAmountCents()) - value(item.getDiscountCents()))).sum();
        if (amount <= 0L) return;
        DistLoanReferralBenefit benefit = saveBenefit(userId, loanOrder.getId(), sourceOrderId,
            "paid_installment_refund", null, amount, STATUS_AVAILABLE, key);
        createIncome(benefit, sourceOrderId, amount, "milestone_paid_installment_refund",
            key + ":INCOME", "{\"version\":\"loan_referral_v1\"}");
    }

    private void reverseLegacyBenefit(DistLoanReferralBenefit benefit, Long sourceOrderId) {
        if ("one_month_exemption".equals(benefit.getBenefitType())
                && removeDiscountWhileUnpaid(benefit)) {
            markReversed(benefit, sourceOrderId);
            return;
        }
        if (List.of("applied", STATUS_AVAILABLE).contains(benefit.getBenefitStatus())) {
            createDebt(benefit, sourceOrderId, value(benefit.getAmountCents()), "legacy_recovery");
            benefit.setBenefitStatus(STATUS_DEBT);
            benefit.setReversalSourceOrderId(sourceOrderId);
            updateById(benefit);
        }
    }

    private boolean removeDiscountWhileUnpaid(DistLoanReferralBenefit benefit) {
        if (benefit.getRepaymentRecordId() == null) return false;
        CarOrderRepaymentRecord repayment = repaymentMapper.selectById(benefit.getRepaymentRecordId());
        if (repayment == null || !"unpaid".equals(repayment.getStatus())) return false;
        long next = Math.max(0L, value(repayment.getDiscountCents()) - value(benefit.getAmountCents()));
        return repaymentMapper.update(null, new LambdaUpdateWrapper<CarOrderRepaymentRecord>()
            .eq(CarOrderRepaymentRecord::getId, repayment.getId())
            .eq(CarOrderRepaymentRecord::getStatus, "unpaid")
            .eq(CarOrderRepaymentRecord::getDiscountCents, repayment.getDiscountCents())
            .set(CarOrderRepaymentRecord::getDiscountCents, next)) == 1;
    }

    private DistLoanReferralBenefit saveBenefit(Long userId, Long loanOrderId, Long sourceOrderId,
                                                String type, Long repaymentId, long amount,
                                                String status, String key) {
        DistLoanReferralBenefit benefit = new DistLoanReferralBenefit();
        benefit.setBeneficiaryUserId(userId);
        benefit.setLoanOrderId(loanOrderId);
        benefit.setSourceReferralOrderId(sourceOrderId);
        benefit.setBenefitType(type);
        benefit.setRepaymentRecordId(repaymentId);
        benefit.setAmountCents(amount);
        benefit.setBenefitStatus(status);
        benefit.setIdempotencyKey(key);
        benefit.setMilestoneCounted(0);
        benefit.setAppliedTime(LocalDateTime.now());
        benefit.setCreateTime(LocalDateTime.now());
        try {
            save(benefit);
        } catch (DuplicateKeyException duplicate) {
            return getOne(new LambdaQueryWrapper<DistLoanReferralBenefit>()
                .eq(DistLoanReferralBenefit::getIdempotencyKey, key).last("LIMIT 1"), false);
        }
        return benefit;
    }

    private long completedReferralCount(Long userId) {
        return referralRecordService.count(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getReferrerId, userId)
            .eq(DistReferralRecord::getReferralType, "car")
            .in(DistReferralRecord::getStatus, "delivered", "completed"));
    }

    private CarOrder findLegacyOwnLoanOrder(Long userId) {
        return orderMapper.selectOne(new LambdaQueryWrapper<CarOrder>()
            .and(query -> query.eq(CarOrder::getCustomerUserId, userId)
                .or().eq(CarOrder::getUserId, userId))
            .eq(CarOrder::getPaymentType, PaymentType.LOAN)
            .isNotNull(CarOrder::getContractSignedTime)
            .orderByDesc(CarOrder::getDeliveredTime)
            .orderByDesc(CarOrder::getId).last("LIMIT 1"), false);
    }

    private long value(Long amount) {
        return amount == null ? 0L : amount;
    }

    private record LoanCandidate(CarOrder order, LocalDate nearestDue) { }

    public record BenefitOverview(String nextRewardMode, Long activeLoanOrderId,
                                  String activeLoanInstitution, Long remainingPrincipalCents,
                                  Integer pendingDeliveryBenefits, Integer financePendingBenefits,
                                  Integer validMilestoneCount, Long settlementCaseId,
                                  String settlementStatus) { }
}
