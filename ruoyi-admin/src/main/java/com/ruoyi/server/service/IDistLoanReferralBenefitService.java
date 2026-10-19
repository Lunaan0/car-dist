package com.ruoyi.server.service;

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

import java.util.HashSet;

import java.util.List;

import java.util.Map;

import java.util.Objects;

import java.util.Set;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.server.service.impl.DistLoanReferralBenefitServiceImpl;

/** DistLoanReferralBenefit 表的 MyBatis-Plus 服务契约。 */
public interface IDistLoanReferralBenefitService extends IService<DistLoanReferralBenefit> {
    String MODE_CASH = "CASH";
    String MODE_LOAN_OFFSET = "LOAN_OFFSET";
    String MODE_CASH_CONVERTED = "CASH_CONVERTED";
    String STATUS_PENDING_DELIVERY = "pending_delivery";
    String STATUS_CLAIMABLE = "claimable";
    String STATUS_REVIEW_PENDING = "review_pending";
    String STATUS_FINANCE_PENDING = "finance_pending";
    String STATUS_MERGED_SETTLEMENT = "merged_settlement";
    String STATUS_FULFILLED = "fulfilled";
    String STATUS_REVERSED = "reversed";
    String freezeRewardMode(Long beneficiaryUserId, CarOrder sourceOrder, DistReferralRecord referralRecord);
    void onSuccessfulReferral(Long beneficiaryUserId, Long sourceReferralOrderId);
    String onReferralDelivered(Long beneficiaryUserId, Long sourceReferralOrderId);
    List<AppReferralLoanOptionVO> listEligibleLoanOptions(Long userId, String redemptionType);
    void submitMonthlyOffset(Long userId, Long referralRecordId, Long loanOrderId);
    void reviewMonthlyApplication(Long benefitId, ReferralBenefitReviewDTO dto);
    void confirmCompanyPayment(LoanBenefitPaymentConfirmDTO dto);
    List<DistReferralPaymentWorkVO> listPaymentWorkOrders(String status);
    List<DistLoanSettlementWorkVO> listSettlementCases(String status);
    String getBenefitPaymentProofUrl(Long benefitId);
    String getSettlementPaymentProofUrl(Long settlementCaseId);
    DistLoanReferralBenefitServiceImpl.BenefitOverview getBenefitOverview(Long beneficiaryUserId);
    void submitSettlementApplication(Long userId, Long loanOrderId);
    void reviewSettlementApplication(Long settlementCaseId, ReferralBenefitReviewDTO dto);
    void saveSettlementQuote(LoanSettlementQuoteDTO dto);
    void confirmSettlementPayment(LoanSettlementPaymentDTO dto);
    void onReferralOrderRefund(Long sourceReferralOrderId);
    DistLoanReferralBenefit findV2Benefit(Long sourceReferralOrderId);
    DistLoanSettlementCase findSettlementCase(Long beneficiaryUserId);
    boolean hasActiveLoanForRewards(Long userId);
}
