package com.ruoyi.backend.service.impl;

import static org.apache.commons.lang3.StringUtils.trimToNull;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarFinanceApprovalRecord;
import com.ruoyi.backend.entity.domain.CarFinanceCase;
import com.ruoyi.backend.entity.domain.CarFinanceMaterial;
import com.ruoyi.backend.entity.domain.CarInsurancePolicy;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarOrderRepaymentRecord;
import com.ruoyi.backend.entity.domain.CarVariant;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.FinanceCaseQueryDTO;
import com.ruoyi.backend.entity.dto.FinanceCaseSaveDTO;
import com.ruoyi.backend.entity.dto.FinanceCaseTransitionDTO;
import com.ruoyi.backend.entity.dto.FinanceMaterialSaveDTO;
import com.ruoyi.backend.entity.dto.FinanceMaterialReviewDTO;
import com.ruoyi.backend.entity.dto.FinanceMaterialSupplementDTO;
import com.ruoyi.backend.entity.dto.FinanceRepaymentRegisterDTO;
import com.ruoyi.backend.entity.vo.FinanceApprovalRecordVO;
import com.ruoyi.backend.entity.vo.FinanceCaseVO;
import com.ruoyi.backend.entity.vo.FinanceCaseOverviewVO;
import com.ruoyi.backend.entity.vo.FinanceLoanOrderOptionVO;
import com.ruoyi.backend.entity.vo.FinanceMaterialVO;
import com.ruoyi.backend.entity.vo.FinanceRepaymentRecordVO;
import com.ruoyi.backend.enums.PaymentType;
import com.ruoyi.backend.mapper.CarFinanceApprovalRecordMapper;
import com.ruoyi.backend.mapper.CarFinanceCaseMapper;
import com.ruoyi.backend.mapper.CarFinanceMaterialMapper;
import com.ruoyi.backend.mapper.CarInsurancePolicyMapper;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.CarOrderRepaymentRecordMapper;
import com.ruoyi.backend.mapper.CarVariantMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.backend.service.ICarFinanceService;
import com.ruoyi.backend.service.BusinessOutboxService;
import com.ruoyi.backend.service.DepartmentTaskScopePolicy;
import com.ruoyi.backend.service.OrderDepartmentTaskService;
import com.ruoyi.backend.service.OwnerLoanApplicationService;
import com.ruoyi.backend.service.finance.BankLoanProvider;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.extend.config.S3ObjectStorageProperties;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 金融档案、审批、放款及月供台账的统一服务。 */
@Service
@RequiredArgsConstructor
public class CarFinanceServiceImpl implements ICarFinanceService {
    public static final String DRAFT = "draft";
    public static final String MATERIAL_REVIEW = "material_review";
    public static final String APPROVAL_IN_PROGRESS = "approval_in_progress";
    public static final String APPROVED = "approved";
    public static final String REJECTED = "rejected";
    public static final String FUNDING_IN_PROGRESS = "funding_in_progress";
    public static final String FUNDED = "funded";
    public static final String REPAYING = "repaying";
    public static final String SETTLED = "settled";

    private final CarFinanceCaseMapper financeCaseMapper;
    private final CarFinanceMaterialMapper financeMaterialMapper;
    private final CarFinanceApprovalRecordMapper approvalRecordMapper;
    private final CarInsurancePolicyMapper insurancePolicyMapper;
    private final DistOrderMapper orderMapper;
    private final CarOrderInfoMapper orderInfoMapper;
    private final CarOrderRepaymentRecordMapper repaymentRecordMapper;
    private final CarVariantMapper carVariantMapper;
    private final DistUserMapper distUserMapper;
    private final ObjectStorageService objectStorageService;
    private final S3ObjectStorageProperties objectStorageProperties;
    private final DepartmentTaskScopePolicy departmentTaskScopePolicy;
    private final OrderDepartmentTaskService orderDepartmentTaskService;
    private final BusinessOutboxService outboxService;
    private final List<BankLoanProvider> bankLoanProviders;

    @Override
    public IPage<FinanceCaseVO> listCases(FinanceCaseQueryDTO queryDTO) {
        FinanceCaseQueryDTO query = queryDTO == null ? new FinanceCaseQueryDTO() : queryDTO;
        int pageNum = PageUtils.normalizePageNum(query.getPageNum());
        int pageSize = PageUtils.normalizePageSize(query.getPageSize(), 10, 50);
        LambdaQueryWrapper<CarFinanceCase> wrapper = new LambdaQueryWrapper<CarFinanceCase>()
            .eq(StringUtils.hasText(query.getStatus()), CarFinanceCase::getStatus, query.getStatus())
            .like(StringUtils.hasText(query.getInstitutionName()), CarFinanceCase::getInstitutionName, query.getInstitutionName());
        applyFinanceScope(wrapper);
        if (StringUtils.hasText(query.getOrderNo()) || StringUtils.hasText(query.getPaymentType())) {
            PaymentType paymentType = null;
            if (StringUtils.hasText(query.getPaymentType())) {
                paymentType = PaymentType.fromValue(query.getPaymentType().trim());
                if (paymentType == null) {
                    throw new ServiceException("付款方式仅支持 loan 或 full");
                }
            }
            List<Long> orderIds = orderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
                    .select(CarOrder::getId)
                    .like(StringUtils.hasText(query.getOrderNo()), CarOrder::getOrderNo, query.getOrderNo())
                    .eq(paymentType != null, CarOrder::getPaymentType, paymentType))
                .stream().map(CarOrder::getId).collect(Collectors.toList());
            if (orderIds.isEmpty()) return new Page<>(pageNum, pageSize, 0);
            wrapper.in(CarFinanceCase::getOrderId, orderIds);
        }
        Page<CarFinanceCase> page = financeCaseMapper.selectPage(new Page<>(pageNum, pageSize),
            wrapper.orderByDesc(CarFinanceCase::getUpdateTime));
        Page<FinanceCaseVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(page.getRecords().stream().map(item -> toCaseVo(item, false)).collect(Collectors.toList()));
        return result;
    }

    @Override
    public FinanceCaseOverviewVO getOverview() {
        LambdaQueryWrapper<CarFinanceCase> caseQuery = new LambdaQueryWrapper<>();
        applyFinanceScope(caseQuery);
        List<CarFinanceCase> cases = financeCaseMapper.selectList(caseQuery);
        FinanceCaseOverviewVO overview = new FinanceCaseOverviewVO();
        overview.setTotalCaseCount(cases.size());
        overview.setMaterialReviewCount(countCasesByStatus(cases, MATERIAL_REVIEW));
        overview.setApprovalPendingCount(countCasesByStatus(cases, APPROVAL_IN_PROGRESS));
        overview.setFundingPendingCount(countCasesByStatus(cases, FUNDING_IN_PROGRESS));
        overview.setRejectedCaseCount(countCasesByStatus(cases, REJECTED));
        if (cases.isEmpty()) {
            return overview;
        }

        Set<Long> caseIds = cases.stream().map(CarFinanceCase::getId).collect(Collectors.toSet());
        Set<Long> orderIds = cases.stream().map(CarFinanceCase::getOrderId).collect(Collectors.toSet());
        Set<Long> rejectedMaterialCaseIds = financeMaterialMapper.selectList(new LambdaQueryWrapper<CarFinanceMaterial>()
                .in(CarFinanceMaterial::getFinanceCaseId, caseIds)
                .eq(CarFinanceMaterial::getIsCurrent, true)
                .eq(CarFinanceMaterial::getReviewStatus, "rejected"))
            .stream().map(CarFinanceMaterial::getFinanceCaseId).collect(Collectors.toSet());
        Set<Long> overdueOrderIds = repaymentRecordMapper.selectList(new LambdaQueryWrapper<CarOrderRepaymentRecord>()
                .in(CarOrderRepaymentRecord::getOrderId, orderIds)
                .lt(CarOrderRepaymentRecord::getDueDate, LocalDate.now())
                .ne(CarOrderRepaymentRecord::getStatus, "paid"))
            .stream().map(CarOrderRepaymentRecord::getOrderId).collect(Collectors.toSet());
        Set<Long> overdueCaseIds = cases.stream()
            .filter(item -> overdueOrderIds.contains(item.getOrderId()))
            .map(CarFinanceCase::getId).collect(Collectors.toSet());
        Set<Long> riskCaseIds = new HashSet<>(rejectedMaterialCaseIds);
        riskCaseIds.addAll(overdueCaseIds);
        cases.stream().filter(item -> REJECTED.equals(item.getStatus())).map(CarFinanceCase::getId).forEach(riskCaseIds::add);
        overview.setRejectedMaterialCaseCount(rejectedMaterialCaseIds.size());
        overview.setOverdueRepaymentCaseCount(overdueCaseIds.size());
        overview.setRiskCaseCount(riskCaseIds.size());
        return overview;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FinanceCaseVO getCase(Long financeCaseId) {
        CarFinanceCase financeCase = requireAccessibleCase(financeCaseId);
        if (FUNDED.equals(financeCase.getStatus()) || REPAYING.equals(financeCase.getStatus())) {
            // 历史版本可能已进入放款/还款状态但未生成台账；打开详情时按完整方案做一次幂等补偿。
            financeCaseMapper.lockById(financeCaseId);
            financeCase = requireAccessibleCase(financeCaseId);
            ensureRepaymentPlan(financeCase, false);
        }
        return toCaseVo(financeCase, true);
    }

    @Override
    public List<FinanceLoanOrderOptionVO> listLoanOrderOptions() {
        LambdaQueryWrapper<CarOrder> orderQuery = new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getPaymentType, PaymentType.LOAN);
        applyLoanOrderScope(orderQuery);
        List<CarOrder> loanOrders = orderMapper.selectList(orderQuery.orderByDesc(CarOrder::getId));
        if (loanOrders == null || loanOrders.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> archivedOrderIds = financeCaseMapper.selectList(new LambdaQueryWrapper<CarFinanceCase>()
                .select(CarFinanceCase::getOrderId))
            .stream().map(CarFinanceCase::getOrderId).collect(Collectors.toSet());
        return loanOrders.stream().filter(order -> !archivedOrderIds.contains(order.getId()))
            .map(this::toLoanOrderOption).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveCase(FinanceCaseSaveDTO saveDTO) {
        if (saveDTO.getTotalPeriods() % 12 != 0) {
            throw new ServiceException("当前 App 按贷款年限展示，贷款期数必须为12的整数倍");
        }
        CarOrder order = requireLoanOrder(saveDTO.getOrderId());
        assertPurchaseWorkflowReady(order);
        CarOrderInfo orderInfo = requireOrderInfo(order.getId());
        if (orderInfo.getCarPriceCents() == null || orderInfo.getCarPriceCents() <= 0L) {
            throw new ServiceException("订单裸车成交价未确定，不能建立金融方案");
        }
        if (saveDTO.getApprovedAmountCents() > orderInfo.getCarPriceCents()) {
            throw new ServiceException("审批贷款本金不能超过裸车成交价");
        }
        orderDepartmentTaskService.ensurePurchaseTasks(order.getId());
        CarFinanceCase financeCase = financeCaseMapper.selectOne(new LambdaQueryWrapper<CarFinanceCase>()
            .eq(CarFinanceCase::getOrderId, order.getId()).last("limit 1"));
        boolean created = financeCase == null;
        if (!created) {
            // 补件和方案修改必须与提交审批共用父记录行锁。取得锁后重新读取，避免使用等待锁期间已经过期的状态快照。
            financeCaseMapper.lockById(financeCase.getId());
            financeCase = requireCase(financeCase.getId());
            financeCase = claimCaseIfNeeded(financeCase);
        }
        String previousStatus = created ? null : financeCase.getStatus();
        if (created && (saveDTO.getMaterials() == null || saveDTO.getMaterials().isEmpty())) {
            throw new ServiceException("建立金融档案时至少要上传一份按揭资料");
        }
        if (created) {
            financeCase = new CarFinanceCase();
            financeCase.setOrderId(order.getId());
            financeCase.setStatus(DRAFT);
            // 档案建立即视为领取金融任务，后续专员本人和主管部门的查询范围均以此经办人字段为准。
            financeCase.setHandlerSysUserId(SecurityUtils.getUserId());
            financeCase.setCreateBy(SecurityUtils.getUsername());
        } else if (!Arrays.asList(DRAFT, MATERIAL_REVIEW, REJECTED).contains(financeCase.getStatus())) {
            throw new ServiceException("当前金融档案已进入审批或放款阶段，不能修改贷款方案");
        }
        BeanUtils.copyProperties(saveDTO, financeCase, "orderId", "materials");
        financeCase.setInstitutionName(saveDTO.getInstitutionName().trim());
        financeCase.setProductName(saveDTO.getProductName().trim());
        financeCase.setRemark(trimToNull(saveDTO.getRemark()));
        financeCase.setUpdateBy(SecurityUtils.getUsername());
        if (created) {
            try {
                financeCaseMapper.insert(financeCase);
            } catch (DuplicateKeyException exception) {
                // 同一订单只能有一份金融档案。并发创建时复用已成功落库的档案，避免向前端暴露唯一键异常。
                CarFinanceCase concurrentCase = financeCaseMapper.selectOne(new LambdaQueryWrapper<CarFinanceCase>()
                    .eq(CarFinanceCase::getOrderId, order.getId()).last("limit 1"));
                if (concurrentCase == null) {
                    throw exception;
                }
                return concurrentCase.getId();
            }
            appendRecord(financeCase.getId(), null, DRAFT, "创建金融档案");
        } else {
            // 金融档案与审批、放款、还款登记共用状态机。使用状态和更新时间作为快照条件，
            // 避免金融专员保存旧表单时覆盖另一操作刚推进的状态或额度。
            LambdaUpdateWrapper<CarFinanceCase> update = new LambdaUpdateWrapper<CarFinanceCase>()
                .eq(CarFinanceCase::getId, financeCase.getId())
                .eq(CarFinanceCase::getStatus, previousStatus);
            if (financeCase.getUpdateTime() == null) {
                update.isNull(CarFinanceCase::getUpdateTime);
            } else {
                update.eq(CarFinanceCase::getUpdateTime, financeCase.getUpdateTime());
            }
            if (financeCaseMapper.update(financeCase, update) != 1) {
                throw new ServiceException("金融档案已被其他操作修改，请刷新后重试");
            }
        }
        appendMaterials(financeCase, saveDTO.getMaterials());
        syncLoanPlan(financeCase);
        return financeCase.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void transition(FinanceCaseTransitionDTO transitionDTO) {
        financeCaseMapper.lockById(transitionDTO.getFinanceCaseId());
        CarFinanceCase financeCase = claimCaseIfNeeded(requireAccessibleCase(transitionDTO.getFinanceCaseId()));
        assertPurchaseWorkflowReady(requireFinanceOrder(financeCase.getOrderId()));
        String target = transitionDTO.getTargetStatus().trim().toLowerCase();
        if (!canTransition(financeCase.getStatus(), target)) {
            throw new ServiceException("金融状态不能从" + financeCase.getStatus() + "流转到" + target);
        }
        if (REJECTED.equals(target) && !StringUtils.hasText(transitionDTO.getRemark())) {
            throw new ServiceException("审批驳回时必须填写原因");
        }
        if (!FUNDED.equals(target) && transitionDTO.getFirstRepaymentDate() != null) {
            throw new ServiceException("首期还款日只能在确认已放款时补录");
        }
        if (APPROVAL_IN_PROGRESS.equals(target)) {
            // 在提交银行前冻结完整还款方案。此时仍可通过“完善贷款方案”更正，
            // 不让首期还款日为空的案件继续流转到放款环节后才失去修改入口。
            ensureRepaymentPlan(financeCase, true);
            assertMaterialsApproved(financeCase.getId());
        }
        if (APPROVED.equals(target)) {
            assertBankApproval(financeCase, transitionDTO.getRemark());
        }
        if (FUNDING_IN_PROGRESS.equals(target) && transitionDTO.getExpectedFundingDate() == null) {
            throw new ServiceException("进入放款处理中时必须填写预计放款日");
        }
        if (FUNDED.equals(target) && (transitionDTO.getFundedAmountCents() == null || transitionDTO.getFundedAmountCents() <= 0)) {
            throw new ServiceException("登记放款时必须填写实际放款金额");
        }
        if (FUNDED.equals(target) && !transitionDTO.getFundedAmountCents().equals(financeCase.getApprovedAmountCents())) {
            throw new ServiceException("实际放款金额与审批金额不一致，请先重新录入审批方案并完成审批");
        }
        boolean supplementFirstRepaymentDate = false;
        if (FUNDED.equals(target)) {
            supplementFirstRepaymentDate = supplementFirstRepaymentDateForFunding(financeCase, transitionDTO);
        }
        if (FUNDED.equals(target) || REPAYING.equals(target)) {
            // 放款/还款状态必须和可追溯的期次台账同时落库，避免状态已是 repaying 但 App 无月供明细。
            ensureRepaymentPlan(financeCase, true);
        }
        if (SETTLED.equals(target)) {
            assertRepaymentsSettled(financeCase);
        }
        String previous = financeCase.getStatus();
        LocalDateTime now = LocalDateTime.now();
        BankLoanProvider bankProvider = null;
        List<CarFinanceMaterial> materials = null;
        if (APPROVAL_IN_PROGRESS.equals(target)) {
            bankProvider = resolveBankProvider(financeCase.getInstitutionName());
            materials = financeMaterialMapper.selectList(
                new LambdaQueryWrapper<CarFinanceMaterial>()
                    .eq(CarFinanceMaterial::getFinanceCaseId, financeCase.getId())
                    .eq(CarFinanceMaterial::getIsCurrent, true));
        }
        LambdaUpdateWrapper<CarFinanceCase> update = new LambdaUpdateWrapper<CarFinanceCase>()
            .eq(CarFinanceCase::getId, financeCase.getId())
            .eq(CarFinanceCase::getStatus, previous)
            .set(CarFinanceCase::getStatus, target)
            .set(CarFinanceCase::getUpdateBy, SecurityUtils.getUsername())
            .set(APPROVAL_IN_PROGRESS.equals(target), CarFinanceCase::getSubmittedTime, now)
            .set(APPROVED.equals(target), CarFinanceCase::getApprovedTime, now)
            .set(REJECTED.equals(target), CarFinanceCase::getRejectionReason, trimToNull(transitionDTO.getRemark()))
            .set(FUNDING_IN_PROGRESS.equals(target), CarFinanceCase::getExpectedFundingDate, transitionDTO.getExpectedFundingDate())
            // 仅补齐历史空值，不允许通过放款流转覆写金融人员已经确认的还款计划。
            .set(supplementFirstRepaymentDate, CarFinanceCase::getFirstRepaymentDate, financeCase.getFirstRepaymentDate());
        if (FUNDED.equals(target)) {
            update.set(CarFinanceCase::getFundedAmountCents, transitionDTO.getFundedAmountCents())
                .set(CarFinanceCase::getFundedTime, now);
        }
        if (financeCaseMapper.update(null, update) != 1) {
            throw new ServiceException("金融档案状态已变化，请刷新后重试");
        }
        if (bankProvider != null) {
            // 先通过状态 CAS 抢占提交权，再调用银行；固定幂等键保证外部成功而本地事务回滚时可安全重试。
            String idempotencyKey = "CAR_FINANCE_SUBMIT:" + financeCase.getId();
            BankLoanProvider.SubmissionResult submission = bankProvider.submit(
                idempotencyKey, financeCase, materials);
            if (financeCaseMapper.update(null, new LambdaUpdateWrapper<CarFinanceCase>()
                .eq(CarFinanceCase::getId, financeCase.getId())
                .eq(CarFinanceCase::getStatus, target)
                .set(CarFinanceCase::getBankProviderCode, bankProvider.providerCode())
                .set(CarFinanceCase::getBankApplicationNo, submission.externalApplicationNo())
                .set(CarFinanceCase::getBankProviderStatus, submission.providerStatus())
                .set(CarFinanceCase::getBankLastSyncTime, now)) != 1) {
                throw new ServiceException("银行申请已提交，但本地结果保存失败；请使用原申请幂等键重试同步");
            }
        }
        appendRecord(financeCase.getId(), previous, target, trimToNull(transitionDTO.getRemark()));
        if (MATERIAL_REVIEW.equals(target)) {
            outboxService.append("car_order", financeCase.getOrderId(), "LOAN_MATERIALS_SUBMITTED",
                "LOAN_MATERIALS_SUBMITTED:" + financeCase.getId() + ":" + now,
                Map.of("orderId", financeCase.getOrderId(), "financeCaseId", financeCase.getId(),
                    "submittedTime", now.toString()));
        }
        if (REJECTED.equals(target)) {
            outboxService.append("car_order", financeCase.getOrderId(), "LOAN_FINANCE_REJECTED",
                "LOAN_FINANCE_REJECTED:" + financeCase.getId() + ":" + now,
                Map.of("orderId", financeCase.getOrderId(), "financeCaseId", financeCase.getId(),
                    "reason", trimToNull(transitionDTO.getRemark()), "rejectedTime", now.toString()));
        }
        if (APPROVED.equals(target)) {
            outboxService.append("car_order", financeCase.getOrderId(), "LOAN_FINANCE_APPROVED",
                "LOAN_FINANCE_APPROVED:" + financeCase.getId(),
                Map.of("orderId", financeCase.getOrderId(), "financeCaseId", financeCase.getId(),
                    "approvedTime", now.toString()));
        }
        if (FUNDED.equals(target)) {
            outboxService.append("car_order", financeCase.getOrderId(), "LOAN_FINANCE_FUNDED",
                "LOAN_FINANCE_FUNDED:" + financeCase.getId(),
                Map.of("orderId", financeCase.getOrderId(), "financeCaseId", financeCase.getId(),
                    "fundedAmountCents", transitionDTO.getFundedAmountCents(), "fundedTime", now.toString()));
        }
        if (REPAYING.equals(target) || SETTLED.equals(target)) {
            updateOrderRepaymentStatus(financeCase, target);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void registerRepayment(FinanceRepaymentRegisterDTO registerDTO) {
        assertRepaymentAmounts(registerDTO);
        if (safeLong(registerDTO.getDiscountCents()) != 0L) {
            throw new ServiceException("普通还款登记不能填写转介绍抵扣，请从月供代还工单登记公司付款");
        }
        registerRepaymentInternal(registerDTO, false);
    }

    @Override
    public long previewRemainingRepaymentAmount(Long repaymentRecordId) {
        if (repaymentRecordId == null) {
            throw new ServiceException("还款期次不能为空");
        }
        CarOrderRepaymentRecord record = repaymentRecordMapper.selectById(repaymentRecordId);
        if (record == null) {
            throw new ServiceException("还款期次不存在");
        }
        CarFinanceCase financeCase = financeCaseMapper.selectOne(new LambdaQueryWrapper<CarFinanceCase>()
                .eq(CarFinanceCase::getOrderId, record.getOrderId()).last("limit 1"));
        if (financeCase == null || !Arrays.asList(REPAYING, FUNDED).contains(financeCase.getStatus())) {
            throw new ServiceException("当前订单尚未进入还款阶段");
        }
        assertAccessibleCase(financeCase);
        /*
         * 此处服务于后台登记弹窗的展示，而不是本金账务计算：用户看到的“还需还款金额”
         * 是登记本期之后尚未完成期次的合同应还金额之和。当前期即将被登记为已还，
         * 因此即使预览时数据库状态尚未更新，也必须按 ID 排除当前期。
         */
        return listRepayments(record.getOrderId()).stream()
                .filter(item -> !record.getId().equals(item.getId()))
                .filter(item -> !"paid".equals(item.getStatus()) && !"closed".equals(item.getStatus()))
                .mapToLong(item -> safeLong(item.getDueAmountCents()))
                .sum();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public long registerCompanyRepayment(FinanceRepaymentRegisterDTO registerDTO) {
        assertRepaymentAmounts(registerDTO);
        if (safeLong(registerDTO.getDiscountCents()) <= 0L) {
            throw new ServiceException("公司代还登记必须包含有效的月供抵扣金额");
        }
        return registerRepaymentInternal(registerDTO, true);
    }
    /**
     * 正常银行到账与公司代还最终都推进同一份还款台账；两个公开服务入口先完成各自门禁，
     * 再进入这里执行状态 CAS 和贷款汇总更新，避免两套登记逻辑产生不同账务结果。
     */
    private long registerRepaymentInternal(FinanceRepaymentRegisterDTO registerDTO, boolean companyPayment) {
        CarOrderRepaymentRecord record = repaymentRecordMapper.selectById(registerDTO.getRepaymentRecordId());
        if (record == null) throw new ServiceException("还款期次不存在");
        if ("paid".equals(record.getStatus())) throw new ServiceException("该期月供已登记，不可重复操作");
        String previousRecordStatus = record.getStatus();
        CarFinanceCase financeCase = financeCaseMapper.selectOne(new LambdaQueryWrapper<CarFinanceCase>()
                .eq(CarFinanceCase::getOrderId, record.getOrderId()).last("limit 1"));
        if (financeCase == null || !Arrays.asList(REPAYING, FUNDED).contains(financeCase.getStatus())) {
            throw new ServiceException("当前订单尚未进入还款阶段");
        }
        claimCaseIfNeeded(assertAccessibleCase(financeCase));
        long discountCents = registerDTO.getDiscountCents() == null ? 0L : registerDTO.getDiscountCents();
        Long reservedDiscountCents = record.getDiscountCents();
        if (discountCents > safeLong(record.getDueAmountCents())) {
            throw new ServiceException("抵扣金额不能超过本期应还金额");
        }
        if (companyPayment) {
            if (discountCents != safeLong(record.getDueAmountCents())
                    || registerDTO.getActualPaidCents() != safeLong(record.getDueAmountCents())) {
                throw new ServiceException("公司代还必须按银行合同完整支付本期应还金额");
            }
            if (safeLong(reservedDiscountCents) != discountCents) {
                throw new ServiceException("该期月供未被当前公司代还工单完整预占");
            }
        } else {
            if (safeLong(reservedDiscountCents) != 0L) {
                throw new ServiceException("该期月供已由公司代还工单预占，不能登记为车主正常还款");
            }
            /*
             * 当前台账只有未还和已还两种状态，不保存本期未还差额，也不支持将超额金额结转到后续期次。
             * 因此普通银行还款只有在实付金额完整覆盖本期合同应还金额时才能登记为已还，
             * 否则会导致部分还款被排除在“剩余待还金额”之外，形成少算欠款的账务漏洞。
             */
            if (registerDTO.getActualPaidCents() != safeLong(record.getDueAmountCents())) {
                throw new ServiceException("普通还款必须按本期应还金额完整登记，部分还款或超额付款请先调整还款计划");
            }
        }
        long previousRemaining = safeLong(infoRemainingPrincipal(record.getOrderId(), financeCase));
        long remainingPrincipalCents = calculateRemainingPrincipal(
                previousRemaining, financeCase.getAnnualRate(), registerDTO.getActualPaidCents());
        LocalDateTime paidTime = registerDTO.getPaidTime() == null ? LocalDateTime.now() : registerDTO.getPaidTime();
        record.setStatus("paid");
        record.setDiscountCents(discountCents);
        record.setActualPaidCents(registerDTO.getActualPaidCents());
        record.setPaidTime(paidTime);
        LambdaUpdateWrapper<CarOrderRepaymentRecord> repaymentUpdate =
                new LambdaUpdateWrapper<CarOrderRepaymentRecord>()
                        .eq(CarOrderRepaymentRecord::getId, record.getId())
                        .eq(CarOrderRepaymentRecord::getStatus, previousRecordStatus)
                        .set(CarOrderRepaymentRecord::getStatus, "paid")
                        .set(CarOrderRepaymentRecord::getDiscountCents, discountCents)
                        .set(CarOrderRepaymentRecord::getActualPaidCents, registerDTO.getActualPaidCents())
                        .set(CarOrderRepaymentRecord::getPaidTime, paidTime)
                        .set(CarOrderRepaymentRecord::getRemark, trimToNull(registerDTO.getRemark()))
                        .set(CarOrderRepaymentRecord::getUpdateBy, SecurityUtils.getUsername());
        // 期次状态与预占金额共同构成并发裁决条件，避免普通到账登记覆盖刚创建的公司代还预占。
        if (reservedDiscountCents == null) {
            repaymentUpdate.isNull(CarOrderRepaymentRecord::getDiscountCents);
        } else {
            repaymentUpdate.eq(CarOrderRepaymentRecord::getDiscountCents, reservedDiscountCents);
        }
        if (repaymentRecordMapper.update(null, repaymentUpdate) != 1) {
            throw new ServiceException("该期月供已登记或状态已变化，请刷新后重试");
        }

        List<CarOrderRepaymentRecord> records = listRepayments(record.getOrderId());
        int paidPeriods = (int) records.stream().filter(item -> "paid".equals(item.getStatus())).count();
        if (remainingPrincipalCents == 0L && paidPeriods < financeCase.getTotalPeriods()) {
            throw new ServiceException("存在未登记期次，不能将剩余本金登记为0");
        }
        CarOrderInfo info = requireOrderInfo(record.getOrderId());
        Integer previousPaidPeriods = info.getPaidPeriods();
        Long previousRemainingPrincipalCents = info.getRemainingPrincipalCents();
        int totalPeriods = financeCase.getTotalPeriods();
        LocalDate lastPaymentDate = record.getPaidTime().toLocalDate();
        LocalDate nextPaymentDate = records.stream().filter(item -> !"paid".equals(item.getStatus()))
                .map(CarOrderRepaymentRecord::getDueDate).filter(item -> item != null).findFirst().orElse(null);
        boolean settled = paidPeriods >= totalPeriods && remainingPrincipalCents == 0L;
        LambdaUpdateWrapper<CarOrderInfo> orderInfoUpdate = new LambdaUpdateWrapper<CarOrderInfo>()
                .eq(CarOrderInfo::getOrderId, info.getOrderId())
                .set(CarOrderInfo::getPaidPeriods, paidPeriods)
                .set(CarOrderInfo::getRemainingPrincipalCents, remainingPrincipalCents)
                .set(CarOrderInfo::getLastPaymentDate, lastPaymentDate)
                .set(CarOrderInfo::getNextPaymentDate, nextPaymentDate)
                .set(CarOrderInfo::getRepaymentStatus, settled ? SETTLED : REPAYING);
        if (previousPaidPeriods == null) {
            orderInfoUpdate.isNull(CarOrderInfo::getPaidPeriods);
        } else {
            orderInfoUpdate.eq(CarOrderInfo::getPaidPeriods, previousPaidPeriods);
        }
        if (previousRemainingPrincipalCents == null) {
            orderInfoUpdate.isNull(CarOrderInfo::getRemainingPrincipalCents);
        } else {
            orderInfoUpdate.eq(CarOrderInfo::getRemainingPrincipalCents, previousRemainingPrincipalCents);
        }
        if (orderInfoMapper.update(null, orderInfoUpdate) != 1) {
            throw new ServiceException("订单还款汇总已被其他操作更新，请刷新后重试");
        }
        if (settled && !SETTLED.equals(financeCase.getStatus())) {
            String previous = financeCase.getStatus();
            if (financeCaseMapper.update(null, new LambdaUpdateWrapper<CarFinanceCase>()
                    .eq(CarFinanceCase::getId, financeCase.getId())
                    .eq(CarFinanceCase::getStatus, previous)
                    .set(CarFinanceCase::getStatus, SETTLED)
                    .set(CarFinanceCase::getUpdateBy, SecurityUtils.getUsername())) != 1) {
                throw new ServiceException("金融档案状态已变化，请刷新后重试");
            }
            appendRecord(financeCase.getId(), previous, SETTLED, "月供全部登记完成");
        }
        return remainingPrincipalCents;
    }

    /**
     * Controller 的 Bean Validation 只覆盖 HTTP 入口，公司代还会直接调用服务接口。
     * 因此账务必填项必须在服务层再次校验，避免内部调用传入空值后产生半完成台账或空指针异常。
     */
    private void assertRepaymentAmounts(FinanceRepaymentRegisterDTO registerDTO) {
        if (registerDTO == null || registerDTO.getRepaymentRecordId() == null) {
            throw new ServiceException("还款记录不能为空");
        }
        if (registerDTO.getActualPaidCents() == null || registerDTO.getActualPaidCents() <= 0L) {
            throw new ServiceException("实付金额必须大于0");
        }
        if (registerDTO.getPaidTime() != null
                && registerDTO.getPaidTime().isAfter(LocalDateTime.now())) {
            throw new ServiceException("付款时间不能晚于当前时间");
        }
    }

    /**
     * 按等额本息的单期计息顺序拆分已到账金额：先偿还本期利息，剩余部分才冲减本金。
     * 年利率为旧档案缺失时按 0 处理，避免历史订单在迁移后无法继续登记；新建档案仍由 DTO 强制要求填写年利率。
     * 金额全程以分保存，本期利息在分级四舍五入，和前端金额展示及数据库精度保持一致。
     */
    private long calculateRemainingPrincipal(long previousRemainingCents, Double annualRate, Long actualPaidCents) {
        BigDecimal monthlyRate = BigDecimal.valueOf(annualRate == null ? 0D : annualRate)
                .divide(BigDecimal.valueOf(1200), 12, RoundingMode.HALF_UP);
        long interestCents = BigDecimal.valueOf(previousRemainingCents)
                .multiply(monthlyRate)
                .setScale(0, RoundingMode.HALF_UP)
                .longValue();
        long principalPaidCents = Math.max(0L, safeLong(actualPaidCents) - interestCents);
        return Math.max(0L, previousRemainingCents - principalPaidCents);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reviewMaterial(FinanceMaterialReviewDTO reviewDTO) {
        CarFinanceMaterial material = financeMaterialMapper.selectById(reviewDTO.getMaterialId());
        if (material == null) throw new ServiceException("金融资料不存在");
        financeCaseMapper.lockById(material.getFinanceCaseId());
        // 等待父记录锁期间资料或档案状态可能已经变化，必须在锁内重新读取并校验。
        material = financeMaterialMapper.selectById(reviewDTO.getMaterialId());
        if (material == null) throw new ServiceException("金融资料不存在");
        CarFinanceCase financeCase = claimCaseIfNeeded(requireAccessibleCase(material.getFinanceCaseId()));
        if (!Arrays.asList(DRAFT, MATERIAL_REVIEW, REJECTED).contains(financeCase.getStatus())) {
            throw new ServiceException("金融档案已进入审批或后续阶段，不能继续修改资料核验结果");
        }
        if (!"pending".equals(material.getReviewStatus())) {
            throw new ServiceException("资料已完成核验，不能直接改判；请上传新的补充资料");
        }
        if (Boolean.FALSE.equals(material.getIsCurrent())) {
            throw new ServiceException("历史版本仅供查看，不能再次核验");
        }
        String status = reviewDTO.getReviewStatus().trim().toLowerCase();
        if (!Arrays.asList("approved", "rejected").contains(status)) {
            throw new ServiceException("资料核验结果只能为approved或rejected");
        }
        if ("rejected".equals(status) && !StringUtils.hasText(reviewDTO.getReviewRemark())) {
            throw new ServiceException("驳回资料时必须填写原因");
        }
        LocalDateTime reviewedTime = LocalDateTime.now();
        if (financeMaterialMapper.update(null, new LambdaUpdateWrapper<CarFinanceMaterial>()
            .eq(CarFinanceMaterial::getId, material.getId())
            .eq(CarFinanceMaterial::getReviewStatus, "pending")
            .eq(CarFinanceMaterial::getIsCurrent, true)
            .set(CarFinanceMaterial::getReviewStatus, status)
            .set(CarFinanceMaterial::getReviewRemark, trimToNull(reviewDTO.getReviewRemark()))
            .set(CarFinanceMaterial::getReviewedBy, SecurityUtils.getUsername())
            .set(CarFinanceMaterial::getReviewedTime, reviewedTime)
            .set(CarFinanceMaterial::getUpdateBy, SecurityUtils.getUsername())) != 1) {
            throw new ServiceException("资料已被其他操作处理，请刷新后重试");
        }
        if ("rejected".equals(status)) {
            String previousCaseStatus = financeCase.getStatus();
            String reason = trimToNull(reviewDTO.getReviewRemark());
            int caseChanged = financeCaseMapper.update(null, new LambdaUpdateWrapper<CarFinanceCase>()
                .eq(CarFinanceCase::getId, financeCase.getId())
                .in(CarFinanceCase::getStatus, DRAFT, MATERIAL_REVIEW)
                .set(CarFinanceCase::getStatus, REJECTED)
                .set(CarFinanceCase::getRejectionReason, reason)
                .set(CarFinanceCase::getUpdateBy, SecurityUtils.getUsername()));
            if (!REJECTED.equals(previousCaseStatus) && caseChanged != 1) {
                throw new ServiceException("金融档案状态已变化，资料驳回未保存，请刷新后重试");
            }
            // 每一份资料的驳回都写审批记录；只有首次把案件推入 rejected 的操作发送案件级通知。
            appendRecord(financeCase.getId(), previousCaseStatus, REJECTED,
                "资料驳回：" + material.getFileName() + "；原因：" + reason);
            if (caseChanged == 1) {
                outboxService.append("car_order", financeCase.getOrderId(), "LOAN_FINANCE_REJECTED",
                    "LOAN_FINANCE_REJECTED:" + financeCase.getId() + ":" + material.getId(),
                    Map.of("orderId", financeCase.getOrderId(), "financeCaseId", financeCase.getId(),
                        "materialId", material.getId(), "reason", reason,
                        "rejectedTime", reviewedTime.toString()));
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void supplementMaterial(FinanceMaterialSupplementDTO supplementDTO) {
        financeCaseMapper.lockById(supplementDTO.getFinanceCaseId());
        CarFinanceCase financeCase = claimCaseIfNeeded(requireAccessibleCase(supplementDTO.getFinanceCaseId()));
        if (!Arrays.asList(DRAFT, MATERIAL_REVIEW, REJECTED).contains(financeCase.getStatus())) {
            throw new ServiceException("金融档案已进入审批或后续阶段，不能补充资料");
        }

        CarFinanceMaterial replaced = financeMaterialMapper.selectById(supplementDTO.getReplaceMaterialId());
        if (replaced == null || !java.util.Objects.equals(replaced.getFinanceCaseId(), financeCase.getId())
            || Boolean.FALSE.equals(replaced.getIsCurrent())
            || !"rejected".equals(replaced.getReviewStatus())) {
            throw new ServiceException("被替换资料不是当前已驳回附件，不能补件");
        }

        String objectKey = supplementDTO.getObjectKey().trim();
        // 兼容后台补件入口也只能登记当前订单的私有对象，不能绕过车主上传链路的归属约束。
        assertFinanceMaterialObjectKey(financeCase.getOrderId(), objectKey);
        boolean alreadyRegistered = financeMaterialMapper.selectCount(new LambdaQueryWrapper<CarFinanceMaterial>()
            .eq(CarFinanceMaterial::getFinanceCaseId, financeCase.getId())
            .eq(CarFinanceMaterial::getObjectKey, objectKey)) > 0;
        if (alreadyRegistered) {
            throw new ServiceException("该文件已登记到金融档案，请勿重复上传");
        }

        if (financeMaterialMapper.update(null, new LambdaUpdateWrapper<CarFinanceMaterial>()
            .eq(CarFinanceMaterial::getId, replaced.getId())
            .eq(CarFinanceMaterial::getIsCurrent, true)
            .set(CarFinanceMaterial::getIsCurrent, false)
            .set(CarFinanceMaterial::getUpdateBy, SecurityUtils.getUsername())) != 1) {
            throw new ServiceException("资料版本已变化，请刷新后重试");
        }

        CarFinanceMaterial replacement = new CarFinanceMaterial();
        replacement.setFinanceCaseId(financeCase.getId());
        replacement.setMaterialType(replaced.getMaterialType());
        replacement.setMaterialName(replaced.getMaterialName());
        replacement.setFileName(supplementDTO.getFileName().trim());
        replacement.setObjectKey(objectKey);
        replacement.setReviewStatus("pending");
        replacement.setIsCurrent(true);
        replacement.setReplacesMaterialId(replaced.getId());
        replacement.setCreateBy(SecurityUtils.getUsername());
        try {
            if (financeMaterialMapper.insert(replacement) != 1) {
                throw new ServiceException("补充资料登记失败");
            }
        } catch (DuplicateKeyException exception) {
            throw new ServiceException("该驳回资料已完成补传，请刷新后查看");
        }
        appendRecord(financeCase.getId(), financeCase.getStatus(), financeCase.getStatus(),
            "补充资料：" + replaced.getMaterialType() + "，替代附件ID：" + replaced.getId());
    }

    /**
     * 自动建档只负责接收车主资料，历史版本没有在放款流转处补建还款台账。
     * 这里把订单快照中的已有贷款字段回填到金融档案，并在方案完整时幂等生成期次。
     */
    private void ensureRepaymentPlan(CarFinanceCase financeCase, boolean required) {
        hydrateRepaymentPlan(financeCase);
        if (!hasCompleteRepaymentPlan(financeCase)) {
            if (required) validateRepaymentPlan(financeCase);
            return;
        }

        List<CarOrderRepaymentRecord> existing = listRepayments(financeCase.getOrderId());
        if (isCompleteRepaymentSchedule(existing, financeCase.getTotalPeriods())) return;
        if (existing.stream().anyMatch(item -> "paid".equals(item.getStatus()))) {
            if (required) {
                throw new ServiceException("还款台账已有已登记期次，不能自动重建；请先核对金融方案和历史台账");
            }
            return;
        }
        syncLoanPlan(financeCase);
        // syncLoanPlan 会把订单快照初始化为 draft；历史 repaying 案件补偿后要恢复原有业务状态。
        if (REPAYING.equals(financeCase.getStatus())) {
            updateOrderRepaymentStatus(financeCase, REPAYING);
        }
    }

    /** 只补齐空字段，不覆盖金融人员已经确认的方案。 */
    private void hydrateRepaymentPlan(CarFinanceCase financeCase) {
        CarOrderInfo info = requireOrderInfo(financeCase.getOrderId());
        LambdaUpdateWrapper<CarFinanceCase> update = new LambdaUpdateWrapper<CarFinanceCase>()
            .eq(CarFinanceCase::getId, financeCase.getId());
        boolean changed = false;
        if (financeCase.getApprovedAmountCents() == null && info.getLoanAmountCents() != null) {
            financeCase.setApprovedAmountCents(info.getLoanAmountCents());
            update.set(CarFinanceCase::getApprovedAmountCents, info.getLoanAmountCents());
            changed = true;
        }
        if (financeCase.getTotalPeriods() == null && info.getLoanYears() != null && info.getLoanYears() > 0) {
            int totalPeriods = info.getLoanYears() * 12;
            financeCase.setTotalPeriods(totalPeriods);
            update.set(CarFinanceCase::getTotalPeriods, totalPeriods);
            changed = true;
        }
        if (financeCase.getMonthlyPaymentCents() == null && info.getMonthlyPaymentCents() != null) {
            financeCase.setMonthlyPaymentCents(info.getMonthlyPaymentCents());
            update.set(CarFinanceCase::getMonthlyPaymentCents, info.getMonthlyPaymentCents());
            changed = true;
        }
        if (financeCase.getFirstRepaymentDate() == null && info.getNextPaymentDate() != null) {
            financeCase.setFirstRepaymentDate(info.getNextPaymentDate());
            update.set(CarFinanceCase::getFirstRepaymentDate, info.getNextPaymentDate());
            changed = true;
        }
        if (changed && financeCaseMapper.update(null, update) != 1) {
            throw new ServiceException("金融档案贷款方案已被其他操作修改，请刷新后重试");
        }
    }

    private boolean hasCompleteRepaymentPlan(CarFinanceCase financeCase) {
        return financeCase.getApprovedAmountCents() != null && financeCase.getApprovedAmountCents() > 0
            && financeCase.getTotalPeriods() != null && financeCase.getTotalPeriods() > 0
            && financeCase.getMonthlyPaymentCents() != null && financeCase.getMonthlyPaymentCents() > 0
            && financeCase.getFirstRepaymentDate() != null;
    }

    private void validateRepaymentPlan(CarFinanceCase financeCase) {
        if (financeCase.getApprovedAmountCents() == null || financeCase.getApprovedAmountCents() <= 0) {
            throw new ServiceException("贷款方案缺少有效的审批金额，不能生成还款台账");
        }
        if (financeCase.getTotalPeriods() == null || financeCase.getTotalPeriods() <= 0
            || financeCase.getTotalPeriods() > 120 || financeCase.getTotalPeriods() % 12 != 0) {
            throw new ServiceException("贷款方案缺少有效的还款期数，期数必须为12的整数倍且不超过120期");
        }
        if (financeCase.getMonthlyPaymentCents() == null || financeCase.getMonthlyPaymentCents() <= 0) {
            throw new ServiceException("贷款方案缺少有效的月供金额，不能生成还款台账");
        }
        if (financeCase.getFirstRepaymentDate() == null) {
            throw new ServiceException("贷款方案缺少首期还款日，请先在金融档案中补充后再办理放款");
        }
    }

    /**
     * 为历史档案在确认放款时补齐首期还款日。
     *
     * <p>新建或审批前的档案应在贷款方案中完整录入该日期；这里仅用于修复已进入放款阶段的旧数据。
     * 已有日期时不允许借由放款操作改写台账起始日，否则已核对的银行计划会与订单、台账产生不一致。</p>
     *
     * @return 是否需要在本次状态 CAS 更新中持久化补录值
     */
    private boolean supplementFirstRepaymentDateForFunding(CarFinanceCase financeCase,
                                                            FinanceCaseTransitionDTO transitionDTO) {
        LocalDate recordedDate = financeCase.getFirstRepaymentDate();
        LocalDate requestedDate = transitionDTO.getFirstRepaymentDate();
        if (recordedDate != null) {
            if (requestedDate != null && !recordedDate.equals(requestedDate)) {
                throw new ServiceException("首期还款日已存在，不能在放款时修改，请刷新金融档案");
            }
            return false;
        }
        if (requestedDate == null) {
            throw new ServiceException("确认已放款前必须补充首期还款日，请按银行还款计划填写");
        }
        financeCase.setFirstRepaymentDate(requestedDate);
        return true;
    }

    private boolean isCompleteRepaymentSchedule(List<CarOrderRepaymentRecord> records, Integer totalPeriods) {
        if (totalPeriods == null || records == null || records.size() != totalPeriods) return false;
        Set<Integer> periodNumbers = records.stream()
            .filter(item -> item.getPeriodNo() != null && item.getDueDate() != null
                && item.getDueAmountCents() != null && item.getDueAmountCents() > 0)
            .map(CarOrderRepaymentRecord::getPeriodNo)
            .collect(Collectors.toSet());
        if (periodNumbers.size() != totalPeriods) return false;
        for (int period = 1; period <= totalPeriods; period++) {
            if (!periodNumbers.contains(period)) return false;
        }
        return true;
    }

    private void syncLoanPlan(CarFinanceCase financeCase) {
        hydrateRepaymentPlan(financeCase);
        validateRepaymentPlan(financeCase);
        CarOrderInfo info = requireOrderInfo(financeCase.getOrderId());
        long monthly = financeCase.getMonthlyPaymentCents();
        // 仅维护贷款计划字段。车辆里程、质保、上牌节点等字段由其他业务域维护，不能做全对象回写。
        if (orderInfoMapper.update(null, new LambdaUpdateWrapper<CarOrderInfo>()
            .eq(CarOrderInfo::getOrderId, info.getOrderId())
            .set(CarOrderInfo::getLoanAmountCents, financeCase.getApprovedAmountCents())
            .set(CarOrderInfo::getMonthlyPaymentCents, monthly)
            .set(CarOrderInfo::getLoanYears, financeCase.getTotalPeriods() / 12)
            .set(CarOrderInfo::getNextPaymentDate, financeCase.getFirstRepaymentDate())
            .set(CarOrderInfo::getRepaymentBank, financeCase.getInstitutionName())
            .set(CarOrderInfo::getPaidPeriods, 0)
            .set(CarOrderInfo::getRemainingPrincipalCents, financeCase.getApprovedAmountCents())
            .set(CarOrderInfo::getRepaymentStatus, DRAFT)) != 1) {
            throw new ServiceException("订单贷款计划已被删除，请刷新后重试");
        }
        generateRepaymentRecords(financeCase);
    }

    private void generateRepaymentRecords(CarFinanceCase financeCase) {
        List<CarOrderRepaymentRecord> existing = listRepayments(financeCase.getOrderId());
        if (existing.stream().anyMatch(item -> "paid".equals(item.getStatus()))) {
            throw new ServiceException("已有还款登记，不能重建还款计划");
        }
        if (!existing.isEmpty()) repaymentRecordMapper.delete(new LambdaQueryWrapper<CarOrderRepaymentRecord>()
            .eq(CarOrderRepaymentRecord::getOrderId, financeCase.getOrderId()));
        for (int period = 1; period <= financeCase.getTotalPeriods(); period++) {
            CarOrderRepaymentRecord record = new CarOrderRepaymentRecord();
            record.setOrderId(financeCase.getOrderId());
            record.setPeriodNo(period);
            record.setDueDate(financeCase.getFirstRepaymentDate().plusMonths(period - 1L));
            record.setDueAmountCents(financeCase.getMonthlyPaymentCents());
            record.setDiscountCents(0L);
            record.setStatus("unpaid");
            record.setCreateBy(SecurityUtils.getUsername());
            repaymentRecordMapper.insert(record);
        }
    }

    private void updateOrderRepaymentStatus(CarFinanceCase financeCase, String status) {
        CarOrderInfo info = requireOrderInfo(financeCase.getOrderId());
        info.setRepaymentStatus(status);
        if (SETTLED.equals(status)) info.setRemainingPrincipalCents(0L);
        orderInfoMapper.updateById(info);
    }

    private void appendMaterials(CarFinanceCase financeCase, List<FinanceMaterialSaveDTO> materials) {
        if (materials == null || materials.isEmpty()) return;
        Set<String> currentKeys = financeMaterialMapper.selectList(new LambdaQueryWrapper<CarFinanceMaterial>()
                .eq(CarFinanceMaterial::getFinanceCaseId, financeCase.getId()))
            .stream().map(CarFinanceMaterial::getObjectKey).collect(Collectors.toSet());
        for (FinanceMaterialSaveDTO material : materials) {
            if (currentKeys.contains(material.getObjectKey())) continue;
            assertFinanceMaterialObjectKey(financeCase.getOrderId(), material.getObjectKey());
            CarFinanceMaterial entity = new CarFinanceMaterial();
            entity.setFinanceCaseId(financeCase.getId());
            entity.setMaterialType(material.getMaterialType().trim());
            entity.setMaterialName(trimToNull(material.getMaterialName()));
            entity.setFileName(material.getFileName().trim());
            entity.setObjectKey(material.getObjectKey().trim());
            entity.setReviewStatus("pending");
            entity.setIsCurrent(true);
            entity.setCreateBy(SecurityUtils.getUsername());
            financeMaterialMapper.insert(entity);
        }
    }

    private void appendRecord(Long financeCaseId, String fromStatus, String toStatus, String remark) {
        CarFinanceApprovalRecord record = new CarFinanceApprovalRecord();
        record.setFinanceCaseId(financeCaseId);
        record.setFromStatus(fromStatus);
        record.setToStatus(toStatus);
        record.setActionRemark(remark);
        record.setOperatorName(SecurityUtils.getUsername());
        record.setCreateBy(SecurityUtils.getUsername());
        approvalRecordMapper.insert(record);
    }

    private boolean canTransition(String current, String target) {
        Map<String, Set<String>> transitions = new HashMap<>();
        transitions.put(DRAFT, Set.of(MATERIAL_REVIEW));
        transitions.put(MATERIAL_REVIEW, Set.of(APPROVAL_IN_PROGRESS, REJECTED));
        transitions.put(REJECTED, Set.of(MATERIAL_REVIEW));
        transitions.put(APPROVAL_IN_PROGRESS, Set.of(APPROVED, REJECTED));
        transitions.put(APPROVED, Set.of(FUNDING_IN_PROGRESS));
        transitions.put(FUNDING_IN_PROGRESS, Set.of(FUNDED));
        transitions.put(FUNDED, Set.of(REPAYING));
        transitions.put(REPAYING, Set.of(SETTLED));
        return transitions.getOrDefault(current, Collections.emptySet()).contains(target);
    }

    private FinanceCaseVO toCaseVo(CarFinanceCase financeCase, boolean includeDetails) {
        FinanceCaseVO vo = new FinanceCaseVO();
        BeanUtils.copyProperties(financeCase, vo);
        CarOrder order = orderMapper.selectById(financeCase.getOrderId());
        CarOrderInfo info = null;
        if (order != null) {
            vo.setOrderNo(order.getOrderNo());
            vo.setPaymentType(order.getPaymentType() == null ? null : order.getPaymentType().getValue());
            DistUser customer = order.getCustomerUserId() == null ? null : distUserMapper.selectById(order.getCustomerUserId());
            vo.setCustomerName(customer == null ? null : (StringUtils.hasText(customer.getRealName()) ? customer.getRealName() : customer.getUsername()));
            info = orderInfoMapper.selectById(order.getId());
            CarVariant variant = info == null || info.getVariantId() == null ? null : carVariantMapper.selectById(info.getVariantId());
            vo.setVariantName(variant == null ? null : variant.getName());
            // 兼容车主端自动建档及历史档案：订单快照已有的贷款字段用于详情预填，真实档案字段仍优先。
            if (info != null) {
                if (vo.getApprovedAmountCents() == null) vo.setApprovedAmountCents(info.getLoanAmountCents());
                if (vo.getMonthlyPaymentCents() == null) vo.setMonthlyPaymentCents(info.getMonthlyPaymentCents());
                if (vo.getTotalPeriods() == null && info.getLoanYears() != null && info.getLoanYears() > 0) {
                    vo.setTotalPeriods(info.getLoanYears() * 12);
                }
                if (vo.getFirstRepaymentDate() == null) vo.setFirstRepaymentDate(info.getNextPaymentDate());
            }
        }
        // 车主端先建草稿时机构/产品允许为空。历史订单的贷款机构可能已经记录在
        // car_order_info.repayment_bank，产品名称则用贷款期数生成可识别的兼容名称，
        // 避免后台列表把已有贷款方案显示成“/”。真实档案字段始终优先。
        if (!StringUtils.hasText(vo.getInstitutionName()) && info != null
            && StringUtils.hasText(info.getRepaymentBank())) {
            vo.setInstitutionName(info.getRepaymentBank().trim());
        }
        if (!StringUtils.hasText(vo.getInstitutionName())
            && StringUtils.hasText(financeCase.getBankProviderCode())) {
            vo.setInstitutionName("manual".equalsIgnoreCase(financeCase.getBankProviderCode().trim())
                ? "人工贷款通道"
                : financeCase.getBankProviderCode().trim());
        }
        if (!StringUtils.hasText(vo.getInstitutionName())) {
            vo.setInstitutionName("待确认机构");
        }
        if (!StringUtils.hasText(vo.getProductName())) {
            Integer totalPeriods = financeCase.getTotalPeriods();
            if (totalPeriods == null && info != null && info.getLoanYears() != null && info.getLoanYears() > 0) {
                totalPeriods = info.getLoanYears() * 12;
            }
            vo.setProductName(totalPeriods == null || totalPeriods <= 0
                ? "贷款方案（待确认期数）"
                : "贷款方案（" + totalPeriods + "期）");
        }
        List<CarInsurancePolicy> policies = insurancePolicyMapper.selectList(
            new LambdaQueryWrapper<CarInsurancePolicy>()
                .eq(CarInsurancePolicy::getOrderId, financeCase.getOrderId())
                .orderByDesc(CarInsurancePolicy::getId));
        if (policies != null && !policies.isEmpty()) {
            vo.setInsurerName(policies.stream()
                .map(CarInsurancePolicy::getInsurerName)
                .filter(StringUtils::hasText)
                .map(String::trim)
                .distinct()
                .collect(Collectors.joining("、")));
            vo.setInsuranceProductName(policies.stream()
                .map(CarInsurancePolicy::getProductName)
                .filter(StringUtils::hasText)
                .map(String::trim)
                .distinct()
                .collect(Collectors.joining("、")));
        }
        if (includeDetails) {
            vo.setMaterials(financeMaterialMapper.selectList(new LambdaQueryWrapper<CarFinanceMaterial>()
                    .eq(CarFinanceMaterial::getFinanceCaseId, financeCase.getId()).orderByDesc(CarFinanceMaterial::getId))
                .stream().map(this::toMaterialVo).collect(Collectors.toList()));
            vo.setApprovalRecords(approvalRecordMapper.selectList(new LambdaQueryWrapper<CarFinanceApprovalRecord>()
                    .eq(CarFinanceApprovalRecord::getFinanceCaseId, financeCase.getId()).orderByDesc(CarFinanceApprovalRecord::getId))
                .stream().map(this::toApprovalVo).collect(Collectors.toList()));
            vo.setRepaymentRecords(listRepayments(financeCase.getOrderId()).stream()
                .map(this::toRepaymentVo).collect(Collectors.toList()));
        }
        return vo;
    }

    private FinanceLoanOrderOptionVO toLoanOrderOption(CarOrder order) {
        FinanceLoanOrderOptionVO vo = new FinanceLoanOrderOptionVO();
        vo.setOrderId(order.getId());
        vo.setOrderNo(order.getOrderNo());
        CarOrderInfo info = requireOrderInfo(order.getId());
        vo.setLoanAmountCents(info.getLoanAmountCents());
        vo.setMonthlyPaymentCents(info.getMonthlyPaymentCents());
        CarVariant variant = info.getVariantId() == null ? null : carVariantMapper.selectById(info.getVariantId());
        vo.setVariantName(variant == null ? null : variant.getName());
        DistUser customer = order.getCustomerUserId() == null ? null : distUserMapper.selectById(order.getCustomerUserId());
        vo.setCustomerName(customer == null ? null : (StringUtils.hasText(customer.getRealName()) ? customer.getRealName() : customer.getUsername()));
        return vo;
    }

    private FinanceMaterialVO toMaterialVo(CarFinanceMaterial source) { FinanceMaterialVO target = new FinanceMaterialVO(); BeanUtils.copyProperties(source, target); return target; }
    private FinanceApprovalRecordVO toApprovalVo(CarFinanceApprovalRecord source) { FinanceApprovalRecordVO target = new FinanceApprovalRecordVO(); BeanUtils.copyProperties(source, target); return target; }
    private FinanceRepaymentRecordVO toRepaymentVo(CarOrderRepaymentRecord source) { FinanceRepaymentRecordVO target = new FinanceRepaymentRecordVO(); BeanUtils.copyProperties(source, target); return target; }
    private long countCasesByStatus(List<CarFinanceCase> cases, String status) {
        return cases.stream().filter(item -> status.equals(item.getStatus())).count();
    }

    /**
     * 按金融机构选择实际银行适配器。人工通道也是显式适配器，避免未配置时静默假装提交成功。
     */
    private BankLoanProvider resolveBankProvider(String institutionName) {
        return bankLoanProviders.stream()
            .filter(provider -> provider.supports(institutionName))
            .findFirst()
            .orElseThrow(() -> new ServiceException("当前贷款机构尚未配置银行接口或人工通道"));
    }

    private void assertBankApproval(CarFinanceCase financeCase, String remark) {
        BankLoanProvider provider = bankLoanProviders.stream()
            .filter(item -> item.providerCode().equals(financeCase.getBankProviderCode()))
            .findFirst()
            .orElse(null);
        // 兼容接入渠道字段前已经提交的历史档案：只能按人工审批处理，并强制保留可追溯的审批依据。
        if (provider == null || provider.allowsManualApproval()) {
            if (!StringUtils.hasText(remark)) {
                throw new ServiceException("人工确认审批通过时必须填写银行审批依据或回执编号");
            }
            return;
        }
        if (!provider.isApprovalGranted(financeCase.getBankProviderStatus())) {
            throw new ServiceException("银行渠道尚未返回审批通过结果，不能将金融档案标记为审批通过");
        }
    }

    private CarFinanceCase requireCase(Long id) { CarFinanceCase result = financeCaseMapper.selectById(id); if (result == null) throw new ServiceException("金融档案不存在"); return result; }

    /** 金融档案读写均按后台部门任务范围校验，避免列表已过滤但详情接口仍可越权访问。 */
    private CarFinanceCase requireAccessibleCase(Long id) {
        return assertAccessibleCase(requireCase(id));
    }

    private CarFinanceCase assertAccessibleCase(CarFinanceCase result) {
        List<Long> handlerIds = scopedHandlerIds();
        boolean accessible = handlerIds == null
            || (!handlerIds.isEmpty() && handlerIds.contains(result.getHandlerSysUserId()))
            || (result.getHandlerSysUserId() == null
                && departmentTaskScopePolicy.canAccessCurrentHandler(null));
        if (!accessible) {
            throw new ServiceException("无权访问该金融档案");
        }
        return result;
    }

    /** 车主端创建的未分配档案由首次实际处理它的 SELF 范围金融专员原子领取。 */
    private CarFinanceCase claimCaseIfNeeded(CarFinanceCase financeCase) {
        DepartmentTaskScopePolicy.Scope scope = DepartmentTaskScopePolicy.resolveCurrent();
        if (financeCase.getHandlerSysUserId() != null
            || scope.type() != DepartmentTaskScopePolicy.ScopeType.SELF) {
            return financeCase;
        }
        if (financeCaseMapper.update(null, new LambdaUpdateWrapper<CarFinanceCase>()
            .eq(CarFinanceCase::getId, financeCase.getId())
            .isNull(CarFinanceCase::getHandlerSysUserId)
            .set(CarFinanceCase::getHandlerSysUserId, scope.userId())
            .set(CarFinanceCase::getUpdateBy, SecurityUtils.getUsername())) != 1) {
            CarFinanceCase latest = requireCase(financeCase.getId());
            if (!java.util.Objects.equals(latest.getHandlerSysUserId(), scope.userId())) {
                throw new ServiceException("金融档案已由其他专员领取，请刷新列表");
            }
            return latest;
        }
        financeCase.setHandlerSysUserId(scope.userId());
        return financeCase;
    }

    private void applyFinanceScope(LambdaQueryWrapper<CarFinanceCase> wrapper) {
        DepartmentTaskScopePolicy.Scope scope = DepartmentTaskScopePolicy.resolveCurrent();
        switch (scope.type()) {
            case ALL -> { return; }
            case NONE -> wrapper.apply("1 = 0");
            case SELF -> wrapper.and(query -> query.eq(CarFinanceCase::getHandlerSysUserId, scope.userId())
                .or().isNull(CarFinanceCase::getHandlerSysUserId));
            case DEPARTMENT -> {
                List<Long> handlerIds = scopedHandlerIds();
                if (handlerIds.isEmpty()) wrapper.apply("1 = 0");
                else wrapper.in(CarFinanceCase::getHandlerSysUserId, handlerIds);
            }
        }
    }

    private List<Long> scopedHandlerIds() {
        return departmentTaskScopePolicy.resolveCurrentHandlerIds();
    }
    private void applyLoanOrderScope(LambdaQueryWrapper<CarOrder> wrapper) {
        DepartmentTaskScopePolicy.Scope scope = DepartmentTaskScopePolicy.resolveCurrent();
        switch (scope.type()) {
            case ALL -> {
                return;
            }
            case NONE -> wrapper.apply("1 = 0");
            case SELF -> wrapper.and(query -> query.eq(CarOrder::getHandlerSysUserId, scope.userId())
                .or().isNull(CarOrder::getHandlerSysUserId));
            case DEPARTMENT -> {
                List<Long> userIds = departmentTaskScopePolicy.resolveCurrentHandlerIds();
                if (userIds.isEmpty()) {
                    wrapper.apply("1 = 0");
                } else {
                    wrapper.in(CarOrder::getHandlerSysUserId, userIds);
                }
            }
        }
    }

    /** 详情和写入接口必须使用与候选订单相同的范围，不能只依赖前端下拉框过滤。 */
    private boolean isAccessibleLoanOrder(CarOrder order) {
        return departmentTaskScopePolicy.canAccessCurrentHandler(order.getHandlerSysUserId());
    }

    private CarOrder requireLoanOrder(Long id) {
        CarOrder order = orderMapper.selectById(id);
        if (order == null) throw new ServiceException("订单不存在");
        if (order.getPaymentType() != PaymentType.LOAN) throw new ServiceException("只有贷款订单可以建立金融档案");
        if (!isAccessibleLoanOrder(order)) throw new ServiceException("无权为该订单建立金融档案");
        return order;
    }

    private CarOrder requireFinanceOrder(Long id) {
        CarOrder order = orderMapper.selectById(id);
        if (order == null) throw new ServiceException("订单不存在");
        if (order.getPaymentType() != PaymentType.LOAN) throw new ServiceException("当前金融档案关联的不是贷款订单");
        return order;
    }

    private void assertPurchaseWorkflowReady(CarOrder order) {
        if (order.getDepositPaidTime() == null) {
            throw new ServiceException("购车定金支付成功后才能办理贷款");
        }
        if (order.getContractSignedTime() == null) {
            throw new ServiceException("购车合同生效后才能办理贷款");
        }
    }
    private CarOrderInfo requireOrderInfo(Long orderId) { CarOrderInfo info = orderInfoMapper.selectById(orderId); if (info == null) throw new ServiceException("订单金融快照不存在"); return info; }
    private Long infoRemainingPrincipal(Long orderId, CarFinanceCase financeCase) { CarOrderInfo info = requireOrderInfo(orderId); return info.getRemainingPrincipalCents() == null ? financeCase.getApprovedAmountCents() : info.getRemainingPrincipalCents(); }
    private List<CarOrderRepaymentRecord> listRepayments(Long orderId) { return repaymentRecordMapper.selectList(new LambdaQueryWrapper<CarOrderRepaymentRecord>().eq(CarOrderRepaymentRecord::getOrderId, orderId).orderByAsc(CarOrderRepaymentRecord::getPeriodNo)); }
    private void assertMaterialsApproved(Long financeCaseId) {
        List<CarFinanceMaterial> currentMaterials = financeMaterialMapper.selectList(
            new LambdaQueryWrapper<CarFinanceMaterial>()
                .eq(CarFinanceMaterial::getFinanceCaseId, financeCaseId)
                .eq(CarFinanceMaterial::getIsCurrent, true));
        // 单元测试和迁移前快照可能构造 isCurrent=null；仅明确为 false 的版本按历史附件排除。
        currentMaterials = currentMaterials.stream()
            .filter(item -> !Boolean.FALSE.equals(item.getIsCurrent()))
            .collect(Collectors.toList());
        if (currentMaterials.isEmpty()) throw new ServiceException("尚未上传按揭资料，不能提交审批");
        Set<String> currentTypes = currentMaterials.stream()
            .map(CarFinanceMaterial::getMaterialType).filter(StringUtils::hasText).collect(Collectors.toSet());
        List<String> missingTypes = OwnerLoanApplicationService.LOAN_REQUIRED_TYPES.stream()
            .filter(type -> !currentTypes.contains(type))
            .collect(Collectors.toList());
        if (!missingTypes.isEmpty()) {
            throw new ServiceException("缺少必交贷款资料，不能提交审批: " + String.join(",", missingTypes));
        }
        List<String> pendingMaterials = currentMaterials.stream()
            .filter(item -> "pending".equals(item.getReviewStatus()))
            .map(this::materialDisplayName).collect(Collectors.toList());
        if (!pendingMaterials.isEmpty()) {
            throw new ServiceException("以下当前资料尚待核验：" + String.join("、", pendingMaterials));
        }
        List<String> rejectedMaterials = currentMaterials.stream()
            .filter(item -> "rejected".equals(item.getReviewStatus()))
            .map(this::materialDisplayName).collect(Collectors.toList());
        if (!rejectedMaterials.isEmpty()) {
            throw new ServiceException("以下当前资料已驳回，请补件后重新核验：" + String.join("、", rejectedMaterials));
        }
        List<String> abnormalMaterials = currentMaterials.stream()
            .filter(item -> !"approved".equals(item.getReviewStatus()))
            .map(this::materialDisplayName).collect(Collectors.toList());
        if (!abnormalMaterials.isEmpty()) {
            throw new ServiceException("以下当前资料核验状态异常：" + String.join("、", abnormalMaterials));
        }
    }

    private String materialDisplayName(CarFinanceMaterial material) {
        return OwnerLoanApplicationService.OTHER_TYPE.equals(material.getMaterialType())
            && StringUtils.hasText(material.getMaterialName())
            ? material.getMaterialName() : material.getMaterialType();
    }
    /**
     * 结清只能由完整的还款台账驱动，防止后台状态流转绕过每一期的银行回单登记。
     */
    private void assertRepaymentsSettled(CarFinanceCase financeCase) {
        List<CarOrderRepaymentRecord> records = listRepayments(financeCase.getOrderId());
        if (financeCase.getTotalPeriods() == null
            || records.size() != financeCase.getTotalPeriods()
            || records.stream().anyMatch(item -> !"paid".equals(item.getStatus()))
            || safeLong(infoRemainingPrincipal(financeCase.getOrderId(), financeCase)) != 0L) {
            throw new ServiceException("全部月供登记完成且剩余本金为0后才能结清贷款");
        }
    }
    private void assertFinanceMaterialObjectKey(Long orderId, String objectKey) {
        String normalized = trimToNull(objectKey);
        String adminUploadPrefix = "finance/material/order-" + orderId + "/";
        if (normalized != null && normalized.startsWith(adminUploadPrefix)) {
            return;
        }

        /*
         * 金融后台和车主 App 都会把资料登记到同一金融档案：后台目录只按订单划分，
         * 车主目录还包含购车人 ID。这里不能仅按后台目录判断，否则车主已合法上传的
         * 资料在金融人员查看时会被误判为跨订单；同时必须从订单反查真实购车人，避免
         * 仅伪造相同订单号的 owner 目录绕过资料归属校验。
         */
        CarOrder order = orderMapper.selectById(orderId);
        Long ownerUserId = order == null ? null
            : order.getCustomerUserId() != null ? order.getCustomerUserId() : order.getUserId();
        String ownerUploadPrefix = ownerUserId == null ? null
            : "finance/material/owner-" + ownerUserId + "/order-" + orderId + "/";
        if (ownerUploadPrefix == null || normalized == null || !normalized.startsWith(ownerUploadPrefix)) {
            throw new ServiceException("金融资料不属于当前订单，请通过该订单的金融资料入口重新上传");
        }
    }

    @Override
    public String getMaterialUploadFolder(Long orderId) {
        CarOrder order = requireLoanOrder(orderId);
        assertPurchaseWorkflowReady(order);
        orderDepartmentTaskService.ensurePurchaseTasks(orderId);
        return "finance/material/order-" + orderId;
    }

    @Override
    public String getPresignedMaterialUrl(Long financeCaseId, String objectKey) {
        CarFinanceCase financeCase = requireAccessibleCase(financeCaseId);
        String normalized = trimToNull(objectKey);
        assertFinanceMaterialObjectKey(financeCase.getOrderId(), normalized);
        boolean registered = financeMaterialMapper.selectCount(new LambdaQueryWrapper<CarFinanceMaterial>()
            .eq(CarFinanceMaterial::getFinanceCaseId, financeCaseId)
            .eq(CarFinanceMaterial::getObjectKey, normalized)) > 0;
        if (!registered) {
            throw new ServiceException("金融资料未登记到金融档案，禁止生成访问地址");
        }
        return objectStorageService.createPresignedPreviewUrl(objectStorageProperties.getPrivateBucket(), normalized);
    }

    @Override
    public String getPresignedMaterialDownloadUrl(Long materialId) {
        CarFinanceMaterial material = financeMaterialMapper.selectById(materialId);
        if (material == null) {
            throw new ServiceException("金融资料不存在");
        }
        CarFinanceCase financeCase = requireAccessibleCase(material.getFinanceCaseId());
        String objectKey = trimToNull(material.getObjectKey());
        assertFinanceMaterialObjectKey(financeCase.getOrderId(), objectKey);
        return objectStorageService.createPresignedDownloadUrl(
            objectStorageProperties.getPrivateBucket(), objectKey, material.getFileName());
    }
    private long safeLong(Long value) { return value == null ? 0L : value; }
}
