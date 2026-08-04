package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderRepaymentRecord;
import com.ruoyi.backend.entity.domain.DistLoanReferralBenefit;
import com.ruoyi.backend.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.enums.PaymentType;
import com.ruoyi.backend.mapper.CarOrderRepaymentRecordMapper;
import com.ruoyi.backend.mapper.DistLoanReferralBenefitMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 推荐权益状态机：第一次成功推荐可免一期月供；第十台时返还此前实付月供；
 * 作为门槛来源的订单退款后，已经兑现的权益转为债务追偿。
 */
@Service
@RequiredArgsConstructor
public class LoanReferralBenefitService
    extends ServiceImpl<DistLoanReferralBenefitMapper, DistLoanReferralBenefit> {

    private final DistOrderMapper orderMapper;
    private final CarOrderRepaymentRecordMapper repaymentMapper;
    private final DistReferralRecordService referralRecordService;
    private final DistReferralIncomeDetailService incomeDetailService;

    @Transactional(rollbackFor = Exception.class)
    public void onSuccessfulReferral(Long beneficiaryUserId, Long sourceReferralOrderId) {
        if (beneficiaryUserId == null) {
            return;
        }
        long completedCount = completedReferralCount(beneficiaryUserId);
        CarOrder loanOrder = findOwnLoanOrder(beneficiaryUserId);
        if (loanOrder == null) {
            return;
        }
        if (completedCount == 1) {
            applyFirstMonthExemption(beneficiaryUserId, loanOrder, sourceReferralOrderId);
        }
        if (completedCount >= 10) {
            applyTenOrderRefund(beneficiaryUserId, loanOrder, sourceReferralOrderId);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void onReferralOrderRefund(Long sourceReferralOrderId) {
        List<DistLoanReferralBenefit> benefits = list(new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getSourceReferralOrderId, sourceReferralOrderId)
            .in(DistLoanReferralBenefit::getBenefitStatus, "applied", "available"));
        for (DistLoanReferralBenefit benefit : benefits) {
            if ("one_month_exemption".equals(benefit.getBenefitType())) {
                reverseExemptionOrCreateDebt(benefit, sourceReferralOrderId);
            } else if ("paid_installment_refund".equals(benefit.getBenefitType())
                && completedReferralCount(benefit.getBeneficiaryUserId()) < 10) {
                createDebt(benefit, sourceReferralOrderId, benefit.getAmountCents());
                benefit.setBenefitStatus("reversed");
                benefit.setUpdateTime(LocalDateTime.now());
                updateById(benefit);
            }
        }
    }

    private void applyFirstMonthExemption(Long userId, CarOrder loanOrder, Long sourceOrderId) {
        String key = "FIRST_REFERRAL_MONTH:" + userId + ":" + loanOrder.getId();
        if (exists(key)) {
            return;
        }
        CarOrderRepaymentRecord repayment = repaymentMapper.selectOne(
            new LambdaQueryWrapper<CarOrderRepaymentRecord>()
                .eq(CarOrderRepaymentRecord::getOrderId, loanOrder.getId())
                .eq(CarOrderRepaymentRecord::getStatus, "unpaid")
                .orderByAsc(CarOrderRepaymentRecord::getPeriodNo)
                .last("LIMIT 1"));
        if (repayment == null || repayment.getDueAmountCents() == null
            || repayment.getDueAmountCents() <= 0) {
            return;
        }
        long existingDiscount = repayment.getDiscountCents() == null ? 0L : repayment.getDiscountCents();
        long exemption = Math.max(0L, repayment.getDueAmountCents() - existingDiscount);
        if (exemption == 0L) {
            return;
        }
        LambdaUpdateWrapper<CarOrderRepaymentRecord> discountUpdate = new LambdaUpdateWrapper<CarOrderRepaymentRecord>()
            .eq(CarOrderRepaymentRecord::getId, repayment.getId())
            .eq(CarOrderRepaymentRecord::getStatus, "unpaid")
            .set(CarOrderRepaymentRecord::getDiscountCents, repayment.getDueAmountCents());
        if (repayment.getDiscountCents() == null) {
            discountUpdate.isNull(CarOrderRepaymentRecord::getDiscountCents);
        } else {
            discountUpdate.eq(CarOrderRepaymentRecord::getDiscountCents, repayment.getDiscountCents());
        }
        if (repaymentMapper.update(null, discountUpdate) != 1) {
            // 让 Outbox 进入退避重试，不能静默吞掉已经达标但尚未应用的权益。
            throw new ServiceException("还款优惠状态已变化，稍后重新核算推荐权益");
        }
        saveBenefit(userId, loanOrder.getId(), sourceOrderId, "one_month_exemption",
            repayment.getId(), exemption, "applied", key);
    }

    private void applyTenOrderRefund(Long userId, CarOrder loanOrder, Long sourceOrderId) {
        String key = "TEN_REFERRAL_PAID_REFUND:" + userId + ":" + loanOrder.getId();
        if (exists(key)) {
            return;
        }
        List<CarOrderRepaymentRecord> paid = repaymentMapper.selectList(
            new LambdaQueryWrapper<CarOrderRepaymentRecord>()
                .eq(CarOrderRepaymentRecord::getOrderId, loanOrder.getId())
                .eq(CarOrderRepaymentRecord::getStatus, "paid")
                .isNotNull(CarOrderRepaymentRecord::getPaidTime));
        long amount = paid.stream().mapToLong(item ->
            Math.max(0L, value(item.getDueAmountCents()) - value(item.getDiscountCents()))).sum();
        if (amount <= 0) {
            return;
        }
        DistLoanReferralBenefit benefit = saveBenefit(userId, loanOrder.getId(), sourceOrderId,
            "paid_installment_refund", null, amount, "available", key);
        createIncome(benefit, amount, "milestone_paid_installment_refund",
            key + ":INCOME");
    }

    private void reverseExemptionOrCreateDebt(DistLoanReferralBenefit benefit, Long refundOrderId) {
        if (removeDiscountWhileUnpaid(benefit)) {
            benefit.setBenefitStatus("reversed");
            benefit.setReversalSourceOrderId(refundOrderId);
            benefit.setUpdateTime(LocalDateTime.now());
            updateById(benefit);
            return;
        }
        createDebt(benefit, refundOrderId, benefit.getAmountCents());
        benefit.setBenefitStatus("debt");
        benefit.setReversalSourceOrderId(refundOrderId);
        benefit.setUpdateTime(LocalDateTime.now());
        updateById(benefit);
    }

    /**
     * 只有还款记录仍未支付且折扣仍等于本次读取值时才能原地撤回优惠。
     * 若并发付款已经发生，则返回 false 并转为债务追偿；若只是其他优惠刚更新，
     * 重新读取一次后再计算，避免用旧折扣覆盖新值。
     */
    private boolean removeDiscountWhileUnpaid(DistLoanReferralBenefit benefit) {
        if (benefit.getRepaymentRecordId() == null) {
            return false;
        }
        for (int attempt = 0; attempt < 2; attempt++) {
            CarOrderRepaymentRecord repayment = repaymentMapper.selectById(benefit.getRepaymentRecordId());
            if (repayment == null || !"unpaid".equals(repayment.getStatus())) {
                return false;
            }
            Long previousDiscount = repayment.getDiscountCents();
            long nextDiscount = Math.max(0L, value(previousDiscount) - value(benefit.getAmountCents()));
            LambdaUpdateWrapper<CarOrderRepaymentRecord> update = new LambdaUpdateWrapper<CarOrderRepaymentRecord>()
                .eq(CarOrderRepaymentRecord::getId, repayment.getId())
                .eq(CarOrderRepaymentRecord::getStatus, "unpaid")
                .set(CarOrderRepaymentRecord::getDiscountCents, nextDiscount);
            if (previousDiscount == null) {
                update.isNull(CarOrderRepaymentRecord::getDiscountCents);
            } else {
                update.eq(CarOrderRepaymentRecord::getDiscountCents, previousDiscount);
            }
            if (repaymentMapper.update(null, update) == 1) {
                return true;
            }
        }
        throw new ServiceException("还款状态持续变化，稍后重新执行推荐权益退款补偿");
    }

    private void createDebt(DistLoanReferralBenefit source, Long refundOrderId, Long amount) {
        String key = "REFERRAL_DEBT:" + source.getId() + ":" + refundOrderId;
        if (exists(key)) {
            return;
        }
        DistLoanReferralBenefit debt = saveBenefit(source.getBeneficiaryUserId(),
            source.getLoanOrderId(), source.getSourceReferralOrderId(), "debt_recovery",
            source.getRepaymentRecordId(), amount, "debt", key);
        debt.setReversalSourceOrderId(refundOrderId);
        updateById(debt);
        createIncome(debt, -Math.abs(amount), "debt_recovery", key + ":INCOME");
    }

    private void createIncome(DistLoanReferralBenefit benefit, long amount, String type, String businessNo) {
        DistReferralIncomeDetail existing = incomeDetailService.getOne(
            new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .eq(DistReferralIncomeDetail::getBusinessNo, businessNo)
                .last("LIMIT 1"), false);
        if (existing != null) {
            return;
        }
        DistReferralIncomeDetail income = new DistReferralIncomeDetail();
        income.setUserId(benefit.getBeneficiaryUserId());
        income.setOrderId(benefit.getLoanOrderId());
        income.setIncomeType(type);
        income.setBusinessType("loan_referral_benefit");
        income.setBusinessNo(businessNo);
        income.setAmountCents(amount);
        income.setIncomeStatus("available");
        income.setAvailableTime(LocalDateTime.now());
        income.setRuleSnapshot("{\"version\":\"loan_referral_v1\",\"benefitId\":"
            + benefit.getId() + "}");
        income.setCreateBy("loan-referral-event");
        incomeDetailService.save(income);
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

    private boolean exists(String key) {
        return count(new LambdaQueryWrapper<DistLoanReferralBenefit>()
            .eq(DistLoanReferralBenefit::getIdempotencyKey, key)) > 0;
    }

    private long completedReferralCount(Long userId) {
        return referralRecordService.count(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getReferrerId, userId)
            .eq(DistReferralRecord::getReferralType, "car")
            .in(DistReferralRecord::getStatus, "delivered", "completed"));
    }

    private CarOrder findOwnLoanOrder(Long userId) {
        return orderMapper.selectOne(new LambdaQueryWrapper<CarOrder>()
            .and(q -> q.eq(CarOrder::getCustomerUserId, userId)
                .or().eq(CarOrder::getUserId, userId))
            .eq(CarOrder::getPaymentType, PaymentType.LOAN)
            .isNotNull(CarOrder::getContractSignedTime)
            .orderByDesc(CarOrder::getDeliveredTime)
            .orderByDesc(CarOrder::getId)
            .last("LIMIT 1"));
    }

    private long value(Long amount) {
        return amount == null ? 0L : amount;
    }
}
