package com.ruoyi.server.service.impl;

import com.ruoyi.server.support.*;

import com.ruoyi.server.service.IDistLoanReferralBenefitService;
import com.ruoyi.server.service.*;
import com.ruoyi.server.support.DepartmentTaskScopePolicy;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.CarFinanceCase;
import com.ruoyi.server.entity.domain.CarModel;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.domain.CarOrderRepaymentRecord;
import com.ruoyi.server.entity.domain.CarVariant;
import com.ruoyi.server.entity.domain.DistLoanReferralBenefit;
import com.ruoyi.server.entity.domain.DistLoanSettlementCase;
import com.ruoyi.server.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.server.entity.domain.DistReferralRecord;
import com.ruoyi.server.entity.domain.DistReferralReward;
import com.ruoyi.server.entity.domain.DistUserRole;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.FinanceRepaymentRegisterDTO;
import com.ruoyi.server.entity.dto.LoanBenefitPaymentConfirmDTO;
import com.ruoyi.server.entity.dto.LoanSettlementPaymentDTO;
import com.ruoyi.server.entity.dto.LoanSettlementQuoteDTO;
import com.ruoyi.server.entity.dto.ReferralBenefitReviewDTO;
import com.ruoyi.server.entity.vo.AppReferralLoanOptionVO;
import com.ruoyi.server.entity.vo.DistLoanSettlementWorkVO;
import com.ruoyi.server.entity.vo.DistReferralPaymentWorkVO;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.PaymentType;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.mapper.CarFinanceCaseMapper;
import com.ruoyi.server.mapper.CarModelMapper;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.mapper.CarOrderRepaymentRecordMapper;
import com.ruoyi.server.mapper.CarVariantMapper;
import com.ruoyi.server.mapper.DistLoanReferralBenefitMapper;
import com.ruoyi.server.mapper.DistLoanSettlementCaseMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.mapper.DistReferralRewardMapper;
import com.ruoyi.server.mapper.DistUserMapper;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 车主转介绍V2权益状态机。
 *
 * <p>定金到账时只冻结 CASH 或 LOAN_OFFSET 一种模式。贷款权益在被推荐车辆完成合同、
 * 尾款和交付后开放申请，车主选择贷款车辆并通过金融审核后才绑定具体期次；登记银行付款后才把期次标记为公司代还。</p>
 */
@Service
@RequiredArgsConstructor
public class DistLoanReferralBenefitServiceImpl
    extends ServiceImpl<DistLoanReferralBenefitMapper, DistLoanReferralBenefit> implements IDistLoanReferralBenefitService {
    private static final String PERM_EDIT = "dist:finance:edit";
    private static final String PERM_AUDIT = "dist:finance:audit";

    public static final String MODE_CASH = "CASH";
    public static final String MODE_LOAN_OFFSET = "LOAN_OFFSET";
    public static final String MODE_CASH_CONVERTED = "CASH_CONVERTED";
    public static final String STATUS_PENDING_DELIVERY = "pending_delivery";
    public static final String STATUS_CLAIMABLE = "claimable";
    public static final String STATUS_REVIEW_PENDING = "review_pending";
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
    private final CarVariantMapper carVariantMapper;
    private final CarModelMapper carModelMapper;
    private final DistLoanSettlementCaseMapper settlementCaseMapper;
    private final DistReferralRewardMapper referralRewardMapper;
    private final DistUserMapper userMapper;
    private final IDistReferralRecordService referralRecordService;
    private final IDistReferralIncomeDetailService incomeDetailService;
    private final IDistUserRoleService userRoleService;
    private final OwnerReferralV2RuleService ruleService;
    private final ICarFinanceService carFinanceService;
    private final IBusinessOutboxService outboxService;
    private final DepartmentTaskScopePolicy departmentTaskScopePolicy;
    private final ObjectStorageService objectStorageService;
    private final S3ObjectStorageProperties objectStorageProperties;

    /** 定金到账时只幂等冻结现金或贷款模式，不提前绑定具体车辆和还款期次。 */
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
        if (!com.ruoyi.server.utils.DistUserIdentitySupport.hasOwnerIdentity(beneficiary)) {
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

        // 奖励模式只由“是否存在有效贷款”决定，不能因为当前未还期次暂时都被占用就提前切成现金；
        // 否则车主仍有贷款时会错误进入提现路径，且后续无法再使用月供抵扣权益。
        CarOrder loanOrder = findActiveLoan(beneficiaryUserId);
        String mode = loanOrder == null ? MODE_CASH : MODE_LOAN_OFFSET;
        OwnerReferralV2RuleService.RuleSnapshot rule = ruleService.snapshotFor(role);
        DistLoanReferralBenefit benefit = new DistLoanReferralBenefit();
        benefit.setBeneficiaryUserId(beneficiaryUserId);
        benefit.setLoanOrderId(null);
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

    /**
     * 被推荐订单完成合同、尾款和交付后进入结清候选池；单期月供抵扣申请会占用这笔推荐额度，
     * 金融审核驳回并恢复为 claimable 后，额度才重新可用于累计结清。
     */
    @Transactional(rollbackFor = Exception.class)
    public String onReferralDelivered(Long beneficiaryUserId, Long sourceReferralOrderId) {
        DistLoanReferralBenefit benefit = lockV2Benefit(sourceReferralOrderId);
        if (benefit == null) return null;
        boolean loanBenefit = MODE_LOAN_OFFSET.equals(benefit.getRewardMode());
        if (loanBenefit && !STATUS_PENDING_DELIVERY.equals(benefit.getBenefitStatus())) return benefit.getRewardMode();
        if (!loanBenefit && Integer.valueOf(1).equals(benefit.getMilestoneCounted())) return benefit.getRewardMode();
        if (MODE_LOAN_OFFSET.equals(benefit.getRewardMode())) {
            // 只有贷款已经结清或不存在时才转换现金；贷款仍在但期次被占用不能走提现路径。
            // 贷款仍有效但期次暂时没有空位时，保留可申请权益并计入里程碑；
            // 等已有权益完成或贷款状态变化后，车主仍可重新选择可用期次抵扣。
            if (findActiveLoan(beneficiaryUserId) == null) {
                convertSettledLoanBenefitToCash(benefit);
                countMilestone(benefit);
                return MODE_CASH_CONVERTED;
            }
            benefit.setBenefitStatus(STATUS_CLAIMABLE);
            benefit.setUpdateTime(LocalDateTime.now());
            if (!updateById(benefit)) {
                throw new ServiceException("更新推荐权益状态失败");
            }
        }
        countMilestone(benefit);
        return benefit.getRewardMode();
    }

    /** 返回当前车主可用于月供抵扣或整车结清的贷款车辆。 */
    public List<AppReferralLoanOptionVO> listEligibleLoanOptions(Long userId, String redemptionType) {
        boolean monthly = "MONTHLY".equalsIgnoreCase(redemptionType);
        boolean settlement = "FULL_SETTLEMENT".equalsIgnoreCase(redemptionType);
        if (!monthly && !settlement) throw new ServiceException("兑换类型不支持");
        DistUserRole settlementRole = settlement ? userRoleService.getById(userId) : null;
        OwnerReferralV2RuleService.RuleSnapshot settlementRule = settlement
            ? ruleService.snapshotFor(settlementRole) : null;
        List<CarOrder> orders = ownerLoanOrders(userId);
        List<AppReferralLoanOptionVO> result = new ArrayList<>();
        for (CarOrder order : orders) {
            if (!isActiveLoan(order)) continue;
            if (settlement && !isSettlementVehicleWithinLimit(order.getId(), settlementRule.carPriceLimitCents())) continue;
            CarOrderRepaymentRecord next = findEarliestUnoccupiedRepayment(order.getId(), null);
            if (monthly && next == null) continue;
            CarOrderInfo info = orderInfoMapper.selectById(order.getId());
            CarFinanceCase financeCase = latestFinanceCase(order.getId());
            List<CarOrderRepaymentRecord> unpaid = unpaidRecords(order.getId());
            result.add(AppReferralLoanOptionVO.builder()
                .orderId(order.getId())
                .orderNo(maskOrderNo(order.getOrderNo()))
                .vehicleName(resolveVehicleName(info))
                .institutionName(financeCase == null ? null : financeCase.getInstitutionName())
                .monthlyPaymentCents(next == null ? info.getMonthlyPaymentCents() : next.getDueAmountCents())
                .remainingPeriods(unpaid.size())
                .nextDueDate(next == null ? info.getNextPaymentDate() : next.getDueDate())
                .remainingPrincipalCents(info.getRemainingPrincipalCents())
                .build());
        }
        return result;
    }

    /** 用户为指定推荐记录申请抵扣一期月供，并原子预占所选贷款最早可用期次。 */
    @Transactional(rollbackFor = Exception.class)
    public void submitMonthlyOffset(Long userId, Long referralRecordId, Long loanOrderId) {
        lockOwnerRole(userId);
        DistLoanReferralBenefit benefit = getOne(new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getReferralRecordId, referralRecordId)
            .eq(DistLoanReferralBenefit::getBeneficiaryUserId, userId)
            .eq(DistLoanReferralBenefit::getRuleVersion, OwnerReferralV2RuleService.RULE_VERSION)
            .last("FOR UPDATE"), false);
        if (benefit == null) throw new ServiceException("推荐权益不存在或不属于当前用户");
        if (!MODE_LOAN_OFFSET.equals(benefit.getRewardMode())) throw new ServiceException("该推荐记录不是月供抵扣奖励");
        if (!STATUS_CLAIMABLE.equals(benefit.getBenefitStatus())) throw new ServiceException("该推荐权益当前不能重复申请");
        DistReferralRecord record = referralRecordService.getById(referralRecordId);
        String businessStatus = record == null ? null : referralRecordService.resolveBusinessStatus(record);
        if (!List.of("delivered", "completed").contains(businessStatus)) {
            throw new ServiceException("推荐订单尚未完成交付");
        }
        CarOrder loan = requireOwnerActiveLoan(userId, loanOrderId);
        // 车型价格上限仅适用于整车贷款结清；月供抵扣按有效贷款和未占用期次校验。
        CarOrderRepaymentRecord repayment = findEarliestUnoccupiedRepayment(loan.getId(), benefit.getId());
        if (repayment == null) throw new ServiceException("所选贷款当前没有可抵扣期次");
        long amount = value(repayment.getDueAmountCents());
        if (amount <= 0L || !reserveFullPeriod(repayment)) {
            throw new ServiceException("所选贷款期次已变化，请刷新后重试");
        }
        LocalDateTime now = LocalDateTime.now();
        benefit.setLoanOrderId(loan.getId());
        benefit.setRepaymentRecordId(repayment.getId());
        benefit.setAmountCents(amount);
        benefit.setBenefitStatus(STATUS_REVIEW_PENDING);
        benefit.setSubmittedTime(now);
        benefit.setAppliedTime(now);
        benefit.setReviewedBy(null);
        benefit.setReviewedTime(null);
        benefit.setRejectReason(null);
        benefit.setUpdateTime(now);
        if (!updateById(benefit)) throw new ServiceException("提交月供抵扣申请失败");
    }

    /** 金融部审核月供抵扣；驳回时释放预占期次，原推荐权益恢复可申请。 */
    @Transactional(rollbackFor = Exception.class)
    public void reviewMonthlyApplication(Long benefitId, ReferralBenefitReviewDTO dto) {
        DistLoanReferralBenefit benefit = lockBenefit(benefitId);
        if (benefit == null) throw new ServiceException("月供抵扣申请不存在");
        if (!STATUS_REVIEW_PENDING.equals(benefit.getBenefitStatus())) throw new ServiceException("月供抵扣申请已处理");
        assertAccessibleBenefit(benefit, PERM_AUDIT);
        LocalDateTime now = LocalDateTime.now();
        benefit.setReviewedBy(SecurityUtils.getUserId());
        benefit.setReviewedTime(now);
        if (Boolean.TRUE.equals(dto.getApproved())) {
            benefit.setBenefitStatus(STATUS_FINANCE_PENDING);
            benefit.setRejectReason(null);
            outboxService.append("loan_referral_benefit", benefit.getId(),
                "LOAN_REFERRAL_PAYMENT_WORK_CREATED", "LOAN_REFERRAL_PAYMENT_WORK_CREATED:" + benefit.getId(),
                Map.of("benefitId", benefit.getId(), "loanOrderId", benefit.getLoanOrderId(),
                    "repaymentRecordId", benefit.getRepaymentRecordId(), "amountCents", benefit.getAmountCents()));
        } else {
            String reason = normalizeRejectReason(dto.getRejectReason());
            // 审核期间用户可能已自行还款，已执行期次不能再回写折扣；该申请仍回到可申请状态，
            // 车主重新选择下一台贷款或下一期，避免把已还款期次错误释放成可用期次。
            CarOrderRepaymentRecord reserved = benefit.getRepaymentRecordId() == null
                ? null : repaymentMapper.selectById(benefit.getRepaymentRecordId());
            if (reserved != null && !List.of("paid", "closed").contains(reserved.getStatus())) {
                removeReservedDiscount(benefit);
            }
            benefit.setBenefitStatus(STATUS_CLAIMABLE);
            benefit.setLoanOrderId(null);
            benefit.setRepaymentRecordId(null);
            benefit.setAmountCents(0L);
            benefit.setRejectReason(reason);
        }
        benefit.setUpdateTime(now);
        if (!updateById(benefit)) throw new ServiceException("月供抵扣审核状态已变化");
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
        register.setPaidTime(paidTime);
        register.setRemark(dto.getRemark() == null ? "公司代还月供" : dto.getRemark());
        long remainingPrincipalCents = carFinanceService.registerCompanyRepayment(register);

        int updated = baseMapper.update(null, new LambdaUpdateWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getId, benefit.getId())
            .eq(DistLoanReferralBenefit::getBenefitStatus, STATUS_FINANCE_PENDING)
            .set(DistLoanReferralBenefit::getBenefitStatus, STATUS_FULFILLED)
            .set(DistLoanReferralBenefit::getPaymentProofObjectKey, proofObjectKey)
            .set(DistLoanReferralBenefit::getRemainingPrincipalCentsAfter, remainingPrincipalCents)
            .set(DistLoanReferralBenefit::getHandlerSysUserId, SecurityUtils.getUserId())
            .set(DistLoanReferralBenefit::getFulfilledTime, paidTime)
            .set(DistLoanReferralBenefit::getUpdateTime, LocalDateTime.now()));
        if (updated != 1) throw new ServiceException("月供代还工单已被其他人员处理");
    }

    public List<DistReferralPaymentWorkVO> listPaymentWorkOrders(String status) {
        LambdaQueryWrapper<DistLoanReferralBenefit> query = new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getRewardMode, MODE_LOAN_OFFSET)
            .in(DistLoanReferralBenefit::getBenefitStatus,
                STATUS_REVIEW_PENDING, STATUS_FINANCE_PENDING, STATUS_MERGED_SETTLEMENT, STATUS_FULFILLED)
            .orderByAsc(DistLoanReferralBenefit::getId);
        if ("active".equals(status)) {
            query.in(DistLoanReferralBenefit::getBenefitStatus, STATUS_REVIEW_PENDING, STATUS_FINANCE_PENDING);
        } else if (status != null && !status.isBlank()) {
            query.eq(DistLoanReferralBenefit::getBenefitStatus, status);
        }
        List<DistLoanReferralBenefit> result = list(query);
        Map<Long, DistUser> beneficiaryCache = new HashMap<>();
        Map<Long, DistReferralRecord> referralCache = new HashMap<>();
        Map<Long, CarOrderRepaymentRecord> repaymentCache = new HashMap<>();
        Map<Long, LoanOrderDisplay> orderDisplayCache = new HashMap<>();
        List<DistReferralPaymentWorkVO> workOrders = new ArrayList<>(result.size());
        for (DistLoanReferralBenefit item : result) {
            DistUser beneficiary = item.getBeneficiaryUserId() == null ? null
                : beneficiaryCache.computeIfAbsent(item.getBeneficiaryUserId(), userMapper::selectById);
            DistReferralRecord referral = item.getReferralRecordId() == null ? null
                : referralCache.computeIfAbsent(item.getReferralRecordId(), referralRecordService::getById);
            CarOrderRepaymentRecord repayment = item.getRepaymentRecordId() == null ? null
                : repaymentCache.computeIfAbsent(item.getRepaymentRecordId(), repaymentMapper::selectById);
            LoanOrderDisplay loanDisplay = item.getLoanOrderId() == null ? LoanOrderDisplay.empty()
                : orderDisplayCache.computeIfAbsent(item.getLoanOrderId(), this::loadLoanOrderDisplay);
            LoanOrderDisplay referralOrderDisplay = item.getSourceReferralOrderId() == null ? LoanOrderDisplay.empty()
                : orderDisplayCache.computeIfAbsent(item.getSourceReferralOrderId(), this::loadLoanOrderDisplay);

            // 老记录有时缺 referral_record_id；此时仍可从推荐订单取回业务单号，避免列表退回显示数据库主键。
            workOrders.add(DistReferralPaymentWorkVO.builder()
                .id(item.getId())
                .loanOrderId(item.getLoanOrderId())
                .beneficiaryName(beneficiary == null ? null : beneficiary.getRealName())
                .beneficiaryPhone(beneficiary == null ? null : beneficiary.getPhone())
                .loanOrderNo(loanDisplay.orderNo())
                .loanModelName(loanDisplay.modelName())
                .loanVariantName(loanDisplay.variantName())
                .financeInstitutionName(loanDisplay.institutionName())
                .referralCustomerName(referral == null ? null : referral.getRefereeName())
                .referralVehicleName(referral == null || referral.getCarModelName() == null
                    ? referralOrderDisplay.modelName() : referral.getCarModelName())
                .referralOrderNo(referral == null || referral.getOrderNo() == null
                    ? referralOrderDisplay.orderNo() : referral.getOrderNo())
                .repaymentPeriodNo(repayment == null ? null : repayment.getPeriodNo())
                .repaymentDueDate(repayment == null ? null : repayment.getDueDate())
                .amountCents(item.getAmountCents())
                .benefitStatus(item.getBenefitStatus())
                .submittedTime(item.getSubmittedTime())
                .createTime(item.getCreateTime())
                .build());
        }
        return workOrders;
    }

    public List<DistLoanSettlementWorkVO> listSettlementCases(String status) {
        LambdaQueryWrapper<DistLoanSettlementCase> query = new LambdaQueryWrapper<>();
        if ("active".equals(status)) {
            query.in(DistLoanSettlementCase::getSettlementStatus, "review_pending", "pending_quote", "quoted");
        } else if (status != null && !status.isBlank()) {
            query.eq(DistLoanSettlementCase::getSettlementStatus, status);
        }
        List<DistLoanSettlementCase> result = settlementCaseMapper.selectList(
            query.orderByDesc(DistLoanSettlementCase::getId));
        Map<Long, DistUser> beneficiaryCache = new HashMap<>();
        Map<Long, LoanOrderDisplay> orderDisplayCache = new HashMap<>();
        List<DistLoanSettlementWorkVO> workOrders = new ArrayList<>(result.size());
        for (DistLoanSettlementCase item : result) {
            DistUser beneficiary = item.getBeneficiaryUserId() == null ? null
                : beneficiaryCache.computeIfAbsent(item.getBeneficiaryUserId(), userMapper::selectById);
            LoanOrderDisplay loanDisplay = item.getLoanOrderId() == null ? LoanOrderDisplay.empty()
                : orderDisplayCache.computeIfAbsent(item.getLoanOrderId(), this::loadLoanOrderDisplay);
            workOrders.add(DistLoanSettlementWorkVO.builder()
                .id(item.getId())
                .loanOrderId(item.getLoanOrderId())
                .beneficiaryName(beneficiary == null ? null : beneficiary.getRealName())
                .beneficiaryPhone(beneficiary == null ? null : beneficiary.getPhone())
                .loanOrderNo(loanDisplay.orderNo())
                .loanModelName(loanDisplay.modelName())
                .loanVariantName(loanDisplay.variantName())
                .financeInstitutionName(loanDisplay.institutionName())
                .validReferralCount(item.getValidReferralCount())
                .targetReferralCount(item.getTargetReferralCount())
                .bankQuoteCents(item.getBankQuoteCents())
                .actualPayoffCents(item.getActualPayoffCents())
                .quoteExpiryDate(item.getQuoteExpiryDate())
                .settlementStatus(item.getSettlementStatus())
                .submittedTime(item.getSubmittedTime())
                .createTime(item.getCreateTime())
                .build());
        }
        return workOrders;
    }

    /**
     * 将内部订单关联的原始车型和贷款机构名称聚合成列表所需的事实字段。
     * 不在接口层拼金额、手机掩码或状态文案，这些均由管理端按页面格式化。
     */
    private LoanOrderDisplay loadLoanOrderDisplay(Long orderId) {
        CarOrder order = orderMapper.selectById(orderId);
        CarOrderInfo info = orderInfoMapper.selectById(orderId);
        CarVariant variant = info == null || info.getVariantId() == null
            ? null : carVariantMapper.selectById(info.getVariantId());
        CarModel model = variant == null || variant.getModelId() == null
            ? null : carModelMapper.selectById(variant.getModelId());
        CarFinanceCase financeCase = latestFinanceCase(orderId);
        return new LoanOrderDisplay(
            order == null ? null : order.getOrderNo(),
            model == null ? null : model.getName(),
            variant == null ? null : variant.getName(),
            financeCase == null ? null : financeCase.getInstitutionName());
    }

    public String getBenefitPaymentProofUrl(Long benefitId) {
        DistLoanReferralBenefit benefit = getById(benefitId);
        if (benefit == null) throw new ServiceException("月供代还工单不存在");
        String objectKey = validatePaymentProofObjectKey(
            benefit.getLoanOrderId(), benefit.getPaymentProofObjectKey());
        return objectStorageService.createPresignedPreviewUrl(
            objectStorageProperties.getPrivateBucket(), objectKey);
    }

    public String getSettlementPaymentProofUrl(Long settlementCaseId) {
        DistLoanSettlementCase settlement = settlementCaseMapper.selectById(settlementCaseId);
        if (settlement == null) throw new ServiceException("贷款结清工单不存在");
        String objectKey = validatePaymentProofObjectKey(
            settlement.getLoanOrderId(), settlement.getPaymentProofObjectKey());
        return objectStorageService.createPresignedPreviewUrl(
            objectStorageProperties.getPrivateBucket(), objectKey);
    }

    public BenefitOverview getBenefitOverview(Long beneficiaryUserId) {
        DistLoanSettlementCase settlement = findSettlementCase(beneficiaryUserId);
        MilestoneQuota milestoneQuota = milestoneQuota(beneficiaryUserId);
        // 汇总页展示的奖励模式必须与冻结规则一致：有效贷款存在时始终禁止现金提现。
        CarOrder loan = findActiveLoan(beneficiaryUserId);
        CarOrderInfo info = loan == null ? null : orderInfoMapper.selectById(loan.getId());
        CarFinanceCase financeCase = loan == null ? null : latestFinanceCase(loan.getId());
        int pendingDelivery = Math.toIntExact(count(new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getBeneficiaryUserId, beneficiaryUserId)
            .eq(DistLoanReferralBenefit::getBenefitStatus, STATUS_PENDING_DELIVERY)));
        int financePending = Math.toIntExact(count(new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getBeneficiaryUserId, beneficiaryUserId)
            .eq(DistLoanReferralBenefit::getBenefitStatus, STATUS_FINANCE_PENDING)));
        int claimable = Math.toIntExact(count(new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getBeneficiaryUserId, beneficiaryUserId)
            .eq(DistLoanReferralBenefit::getBenefitStatus, STATUS_CLAIMABLE)));
        int reviewPending = Math.toIntExact(count(new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getBeneficiaryUserId, beneficiaryUserId)
            .eq(DistLoanReferralBenefit::getBenefitStatus, STATUS_REVIEW_PENDING)));
        return new BenefitOverview(
            loan == null ? MODE_CASH : MODE_LOAN_OFFSET,
            loan == null ? null : loan.getId(),
            financeCase == null ? null : financeCase.getInstitutionName(),
            info == null ? null : info.getRemainingPrincipalCents(),
            pendingDelivery,
            claimable,
            reviewPending,
            financePending,
            Math.toIntExact(milestoneQuota.availableCount()),
            milestoneQuota.occupiedMonthlyOffsetCount(),
            settlement == null ? null : settlement.getId(),
            settlement == null ? null : settlement.getSettlementStatus(),
            isSettlementLifetimeUsed(beneficiaryUserId));
    }

    /** 达到十单后由用户选择一台有效贷款提交整车结清审核。 */
    @Transactional(rollbackFor = Exception.class)
    public void submitSettlementApplication(Long userId, Long loanOrderId) {
        DistUserRole role = lockOwnerRole(userId);
        OwnerReferralV2RuleService.RuleSnapshot rule = ruleService.snapshotFor(role);
        long validCount = validMilestoneCount(userId);
        if (validCount < rule.milestoneTarget()) throw new ServiceException("尚未达到整车贷款结清里程碑");
        if (isSettlementLifetimeUsed(userId)) throw new ServiceException("整车贷款结清权益终身仅可使用一次");
        CarOrder loan = requireOwnerActiveLoan(userId, loanOrderId);
        DistLoanSettlementCase settlement = lockSettlementByBeneficiary(userId);
        if (settlement != null && !List.of("rejected", "cancelled").contains(settlement.getSettlementStatus())) {
            throw new ServiceException("已有整车贷款结清申请正在办理");
        }
        LocalDateTime now = LocalDateTime.now();
        if (settlement == null) {
            settlement = new DistLoanSettlementCase();
            settlement.setBeneficiaryUserId(userId);
            settlement.setCreateTime(now);
        }
        settlement.setLoanOrderId(loan.getId());
        settlement.setTriggerSourceOrderId(null);
        settlement.setQualificationOrderId(null);
        settlement.setRuleVersion(rule.version());
        settlement.setValidReferralCount((int) Math.min(Integer.MAX_VALUE, validCount));
        settlement.setTargetReferralCount(rule.milestoneTarget());
        settlement.setWindowMonths(rule.windowMonths());
        settlement.setCarPriceLimitCents(rule.carPriceLimitCents());
        settlement.setSettlementStatus("review_pending");
        settlement.setReachedTime(settlement.getReachedTime() == null ? now : settlement.getReachedTime());
        settlement.setSubmittedTime(now);
        settlement.setReviewedBy(null);
        settlement.setReviewedTime(null);
        settlement.setRejectReason(null);
        settlement.setCancelledTime(null);
        settlement.setUpdateTime(now);
        if (settlement.getId() == null) {
            try {
                settlementCaseMapper.insert(settlement);
            } catch (DuplicateKeyException duplicate) {
                throw new ServiceException("整车贷款结清申请已提交，请勿重复操作");
            }
        } else if (settlementCaseMapper.updateById(settlement) != 1) {
            throw new ServiceException("整车贷款结清申请状态已变化");
        }
    }

    /** 金融部审核整车结清申请；通过后衔接既有银行报价与付款流程。 */
    @Transactional(rollbackFor = Exception.class)
    public void reviewSettlementApplication(Long settlementCaseId, ReferralBenefitReviewDTO dto) {
        DistLoanSettlementCase settlement = lockSettlement(settlementCaseId);
        if (settlement == null) throw new ServiceException("整车贷款结清申请不存在");
        if (!"review_pending".equals(settlement.getSettlementStatus())) throw new ServiceException("整车贷款结清申请已处理");
        assertAccessibleSettlement(settlement, PERM_AUDIT);
        LocalDateTime now = LocalDateTime.now();
        settlement.setReviewedBy(SecurityUtils.getUserId());
        settlement.setReviewedTime(now);
        if (Boolean.TRUE.equals(dto.getApproved())) {
            assertSettlementEligibility(settlement);
            settlement.setSettlementStatus("pending_quote");
            settlement.setRejectReason(null);
            outboxService.append("loan_settlement", settlement.getId(), "LOAN_SETTLEMENT_WORK_CREATED",
                "LOAN_SETTLEMENT_WORK_CREATED:" + settlement.getId() + ":" + settlement.getSubmittedTime(),
                Map.of("settlementCaseId", settlement.getId(), "beneficiaryUserId", settlement.getBeneficiaryUserId(),
                    "loanOrderId", settlement.getLoanOrderId(), "validReferralCount", settlement.getValidReferralCount()));
        } else {
            settlement.setSettlementStatus("rejected");
            settlement.setRejectReason(normalizeRejectReason(dto.getRejectReason()));
        }
        settlement.setUpdateTime(now);
        if (settlementCaseMapper.updateById(settlement) != 1) throw new ServiceException("整车贷款结清审核状态已变化");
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
        assertSettlementEligibility(settlement);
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
        // 整车结清成功后，如果车主已没有其他有效贷款，尚未绑定具体期次的旧权益转为现金；
        // 否则这些权益会继续显示为可抵扣，但贷款已不存在，最终形成无法使用的死账。
        convertUnassignedLoanBenefitsToCash(settlement.getBeneficiaryUserId());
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
            if (List.of(STATUS_REVIEW_PENDING, STATUS_FINANCE_PENDING).contains(benefit.getBenefitStatus())) {
                CarOrderRepaymentRecord reserved = benefit.getRepaymentRecordId() == null
                    ? null : repaymentMapper.selectById(benefit.getRepaymentRecordId());
                if (reserved != null && !List.of("paid", "closed").contains(reserved.getStatus())) {
                    removeReservedDiscount(benefit);
                }
                markReversed(benefit, sourceReferralOrderId);
            } else if (List.of(STATUS_PENDING_DELIVERY, STATUS_CLAIMABLE, STATUS_CASH_ACTIVE, STATUS_AVAILABLE,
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

    private void countMilestone(DistLoanReferralBenefit benefit) {
        // 不同推荐订单可能同时完成交付。先锁同一分销商的资格行并 CAS 标记，
        // 避免回调重试重复处理同一笔交付；可用额度由 milestoneQuota 查询并扣除已占用月供权益。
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
        if (!withinWindow || Integer.valueOf(1).equals(benefit.getMilestoneCounted())) return;
        int milestoneMarked = baseMapper.update(null, new LambdaUpdateWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getId, benefit.getId())
            .eq(DistLoanReferralBenefit::getMilestoneCounted, 0)
            .set(DistLoanReferralBenefit::getMilestoneCounted, 1));
        // 同一个交付事件可能由回调重试或 Outbox 补偿并发触发，只有 CAS 成功的事务才计入里程碑。
        if (milestoneMarked != 1) return;
        benefit.setMilestoneCounted(1);
        // 达标只开放申请资格，不自动绑定车辆或创建金融工单。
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

    private CarOrder findActiveLoan(Long userId) {
        return ownerLoanOrders(userId).stream()
            .filter(this::isActiveLoan)
            .findFirst()
            .orElse(null);
    }

    private CarOrder findLoanWithUncoveredCapacity(Long userId) {
        List<CarOrder> candidates = ownerLoanOrders(userId);
        List<LoanCandidate> available = new ArrayList<>();
        for (CarOrder order : candidates) {
            if (!isActiveLoan(order)) continue;
            List<CarOrderRepaymentRecord> unpaid = unpaidRecords(order.getId());
            long reserved = count(new LambdaQueryWrapper<DistLoanReferralBenefit>()
                .eq(DistLoanReferralBenefit::getLoanOrderId, order.getId())
                .eq(DistLoanReferralBenefit::getRewardMode, MODE_LOAN_OFFSET)
                .in(DistLoanReferralBenefit::getBenefitStatus, STATUS_REVIEW_PENDING,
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

    /** V3 方案只按已交车、已放款且仍有未覆盖还款期次的真实贷款判断。 */
    public boolean hasActiveLoanForRewards(Long userId) {
        return userId != null && findLoanWithUncoveredCapacity(userId) != null;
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

    private void convertUnassignedLoanBenefitsToCash(Long beneficiaryUserId) {
        if (findActiveLoan(beneficiaryUserId) != null) return;
        List<DistLoanReferralBenefit> pending = list(new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getBeneficiaryUserId, beneficiaryUserId)
            .eq(DistLoanReferralBenefit::getRewardMode, MODE_LOAN_OFFSET)
            .isNull(DistLoanReferralBenefit::getLoanOrderId)
            .in(DistLoanReferralBenefit::getBenefitStatus, STATUS_PENDING_DELIVERY, STATUS_CLAIMABLE));
        if (pending == null) return;
        for (DistLoanReferralBenefit benefit : pending) {
            convertSettledLoanBenefitToCash(benefit);
        }
    }

    private long validMilestoneCount(Long userId) {
        DistUserRole role = userRoleService.getById(userId);
        if (role == null || role.getDistributorEffectiveAt() == null) return 0L;
        OwnerReferralV2RuleService.RuleSnapshot rule = ruleService.snapshotFor(role);
        return milestoneQuota(userId, role, rule.windowMonths()).availableCount();
    }

    /**
     * 结清资格与单期月供抵扣共用推荐订单额度。审核中、办理中、已代还或并入结清的权益均占用额度；
     * 被驳回后恢复为 claimable，才重新计入可用数量。
     */
    private MilestoneQuota milestoneQuota(Long userId) {
        DistUserRole role = userRoleService.getById(userId);
        if (role == null || role.getDistributorEffectiveAt() == null) {
            return new MilestoneQuota(0L, 0);
        }
        OwnerReferralV2RuleService.RuleSnapshot rule = ruleService.snapshotFor(role);
        return milestoneQuota(userId, role, rule.windowMonths());
    }

    private MilestoneQuota milestoneQuota(Long userId, DistUserRole role, int windowMonths) {
        if (role == null || role.getDistributorEffectiveAt() == null || windowMonths <= 0) {
            return new MilestoneQuota(0L, 0);
        }
        LocalDateTime windowStart = role.getDistributorEffectiveAt();
        LocalDateTime windowEnd = windowStart.plusMonths(windowMonths);
        long qualified = referralRecordService.countLoanSettlementQualifiedOrders(userId, windowStart, windowEnd);
        long occupied = referralRecordService.countLoanSettlementOccupiedOffsetOrders(userId, windowStart, windowEnd);
        int occupiedCount = Math.toIntExact(Math.min(qualified, occupied));
        return new MilestoneQuota(Math.max(0L, qualified - occupiedCount), occupiedCount);
    }

    /** 审核、报价及付款均重新核验，避免审批期间退款或配置修改绕过资格。 */
    private void assertSettlementEligibility(DistLoanSettlementCase settlement) {
        DistUserRole role = userRoleService.getById(settlement.getBeneficiaryUserId());
        OwnerReferralV2RuleService.RuleSnapshot current = ruleService.snapshotFor(role);
        int target = settlement.getTargetReferralCount() != null && settlement.getTargetReferralCount() > 0
            ? settlement.getTargetReferralCount() : current.milestoneTarget();
        int months = settlement.getWindowMonths() != null && settlement.getWindowMonths() > 0
            ? settlement.getWindowMonths() : current.windowMonths();
        long limit = settlement.getCarPriceLimitCents() != null && settlement.getCarPriceLimitCents() > 0
            ? settlement.getCarPriceLimitCents() : current.carPriceLimitCents();
        if (role == null || role.getDistributorEffectiveAt() == null
            || milestoneQuota(settlement.getBeneficiaryUserId(), role, months).availableCount() < target) {
            throw new ServiceException("有效推荐成交订单已不足贷款结清要求，请重新核验");
        }
        requireOwnerActiveLoan(settlement.getBeneficiaryUserId(), settlement.getLoanOrderId());
        assertSettlementVehicleWithinLimit(settlement.getLoanOrderId(), limit);
    }

    private boolean isSettlementVehicleWithinLimit(Long orderId, long limit) {
        try { return limit > 0 && settlementVehiclePriceCents(orderId) <= limit; }
        catch (ServiceException ex) { return false; }
    }

    private void assertSettlementVehicleWithinLimit(Long orderId, long limit) {
        if (limit <= 0 || settlementVehiclePriceCents(orderId) > limit) {
            throw new ServiceException("所选贷款车辆裸车成交价超过贷款结清车型价格上限");
        }
    }

    /** 优先读取订单冻结裸车成交价，兼容历史 carPriceCents 与车型版本价格。 */
    private long settlementVehiclePriceCents(Long orderId) {
        CarOrderInfo info = orderInfoMapper.selectById(orderId);
        if (info == null) throw new ServiceException("所选贷款车辆缺少订单算价信息");
        if (info.getBaseVehiclePriceCents() != null && info.getBaseVehiclePriceCents() > 0) return info.getBaseVehiclePriceCents();
        if (info.getCarPriceCents() != null && info.getCarPriceCents() > 0) return info.getCarPriceCents();
        CarVariant variant = info.getVariantId() == null ? null : carVariantMapper.selectById(info.getVariantId());
        if (variant != null && variant.getPriceCents() != null && variant.getPriceCents() > 0) return variant.getPriceCents();
        throw new ServiceException("所选贷款车辆缺少可核验的裸车成交价");
    }

    private List<CarOrder> ownerLoanOrders(Long userId) {
        return orderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
            .and(query -> query.eq(CarOrder::getCustomerUserId, userId)
                .or().eq(CarOrder::getUserId, userId))
            .eq(CarOrder::getPaymentType, PaymentType.LOAN)
            .isNotNull(CarOrder::getDeliveredTime)
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .orderByAsc(CarOrder::getId));
    }

    private DistUserRole lockOwnerRole(Long userId) {
        DistUserRole role = userRoleService.getOne(new LambdaQueryWrapper<DistUserRole>()
            .eq(DistUserRole::getUserId, userId).last("FOR UPDATE"), false);
        if (role == null) throw new ServiceException("车主身份不存在");
        return role;
    }

    private CarOrder requireOwnerActiveLoan(Long userId, Long loanOrderId) {
        CarOrder loan = orderMapper.selectOne(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getId, loanOrderId)
            .and(query -> query.eq(CarOrder::getCustomerUserId, userId)
                .or().eq(CarOrder::getUserId, userId))
            .last("FOR UPDATE"), false);
        if (loan == null) throw new ServiceException("贷款车辆不存在或不属于当前用户");
        if (!isActiveLoan(loan)) throw new ServiceException("所选贷款已结清或尚未进入还款阶段");
        return loan;
    }

    private boolean isSettlementLifetimeUsed(Long userId) {
        if (legacyMilestoneAlreadyClaimed(userId)) return true;
        DistLoanSettlementCase settlement = findSettlementCase(userId);
        return settlement != null && List.of("payment_confirmed", "recovery").contains(settlement.getSettlementStatus());
    }

    private String normalizeRejectReason(String reason) {
        if (reason == null || reason.isBlank()) throw new ServiceException("驳回时必须填写原因");
        return reason.trim();
    }

    private String maskOrderNo(String orderNo) {
        if (orderNo == null || orderNo.isBlank()) return null;
        String value = orderNo.trim();
        return value.length() <= 4 ? value : "****" + value.substring(value.length() - 4);
    }

    private String resolveVehicleName(CarOrderInfo info) {
        if (info == null || info.getVariantId() == null) return "贷款车辆";
        CarVariant variant = carVariantMapper.selectById(info.getVariantId());
        if (variant == null) return "贷款车辆";
        CarModel model = variant.getModelId() == null ? null : carModelMapper.selectById(variant.getModelId());
        String modelName = model == null ? "" : model.getName();
        String variantName = variant.getName() == null ? "" : variant.getName();
        String name = (modelName + " " + variantName).trim();
        return name.isEmpty() ? "贷款车辆" : name;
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
        return referralRecordService.countValidVehicleReferrals(userId);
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

    private record LoanOrderDisplay(String orderNo, String modelName, String variantName,
                                    String institutionName) {
        private static LoanOrderDisplay empty() {
            return new LoanOrderDisplay(null, null, null, null);
        }
    }

    private record MilestoneQuota(long availableCount, int occupiedMonthlyOffsetCount) { }

    public record BenefitOverview(String nextRewardMode, Long activeLoanOrderId,
                                  String activeLoanInstitution, Long remainingPrincipalCents,
                                  Integer pendingDeliveryBenefits, Integer claimableBenefits,
                                  Integer reviewPendingBenefits, Integer financePendingBenefits,
                                  Integer validMilestoneCount, Integer occupiedMonthlyOffsetCount,
                                  Long settlementCaseId,
                                  String settlementStatus, Boolean settlementLifetimeUsed) { }
}
