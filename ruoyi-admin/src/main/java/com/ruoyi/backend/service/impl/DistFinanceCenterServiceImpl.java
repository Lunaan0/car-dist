package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.domain.DistFinanceSettlement;
import com.ruoyi.backend.entity.domain.DistFinanceWithdrawal;
import com.ruoyi.backend.entity.domain.DistUserBankCard;
import com.ruoyi.backend.entity.dto.FinanceLedgerQueryDTO;
import com.ruoyi.backend.entity.dto.FinanceLedgerReverseDTO;
import com.ruoyi.backend.entity.dto.FinanceAuditDTO;
import com.ruoyi.backend.entity.dto.FinanceSettlementCreateDTO;
import com.ruoyi.backend.entity.dto.FinanceWithdrawalCreateDTO;
import com.ruoyi.backend.entity.dto.DistReportQueryDTO;
import com.ruoyi.backend.entity.vo.FinanceOverviewVO;
import com.ruoyi.backend.entity.vo.FinanceReconciliationVO;
import com.ruoyi.backend.entity.vo.FinanceLedgerVO;
import com.ruoyi.backend.entity.vo.FinanceSettlementVO;
import com.ruoyi.backend.entity.vo.FinanceWithdrawalVO;
import com.ruoyi.backend.entity.vo.DistReportOverviewVO;
import com.ruoyi.backend.mapper.DistFinanceLedgerMapper;
import com.ruoyi.backend.mapper.DistFinanceSettlementMapper;
import com.ruoyi.backend.mapper.DistFinanceWithdrawalMapper;
import com.ruoyi.backend.service.IDistEquityGrantService;
import com.ruoyi.backend.service.IDistFinanceCenterService;
import com.ruoyi.backend.service.IDeliveryRuleConfigService;
import com.ruoyi.backend.service.IDistReportCenterService;
import com.ruoyi.backend.service.IDistUserBankCardService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.MoneyUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.uuid.IdUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.BeanUtils;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

/**
 * 财务现金中心。
 *
 * <p>台账只从已经存在且可追溯的收益来源同步：推荐收益明细为常规佣金，车辆订单的服务费为
 * 无层级交付服务费。分佣规则本身只是一套参数，在尚未产出实际收益记录前不能虚构财务流水。</p>
 */
@Service
@RequiredArgsConstructor
public class DistFinanceCenterServiceImpl implements IDistFinanceCenterService {

    private static final String TYPE_COMMISSION = "commission";
    private static final String TYPE_DELIVERY = "delivery_service_fee";
    private static final String STATUS_AVAILABLE = "available";
    private static final String STATUS_SETTLING = "settling";
    private static final String STATUS_SETTLED = "settled";
    private static final String STATUS_WITHDRAWING = "withdrawing";
    private static final String STATUS_WITHDRAWN = "withdrawn";

    private final DistFinanceLedgerMapper ledgerMapper;
    private final FinanceCommissionSyncService financeCommissionSyncService;
    private final DistFinanceSettlementMapper settlementMapper;
    private final DistFinanceWithdrawalMapper withdrawalMapper;
    private final IDistEquityGrantService equityGrantService;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;
    private final IDistReportCenterService reportCenterService;
    private final IDistUserBankCardService distUserBankCardService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void syncBusinessLedgers() {
        financeCommissionSyncService.syncSourceLedgers();
    }

    @Override
    public FinanceOverviewVO getOverview() {
        FinanceOverviewVO result = new FinanceOverviewVO();
        List<DistFinanceLedger> ledgers = ledgerMapper.selectList(new LambdaQueryWrapper<>());
        result.setLedgerCount((long) ledgers.size());
        result.setAvailableAmountCents(sumByStatus(ledgers, STATUS_AVAILABLE));
        result.setSettlingAmountCents(sumByStatus(ledgers, STATUS_SETTLING));
        result.setSettledAmountCents(sumByStatus(ledgers, STATUS_SETTLED));
        result.setWithdrawnAmountCents(sumByStatus(ledgers, STATUS_WITHDRAWN));
        result.setPendingSettlementCount(settlementMapper.selectCount(new LambdaQueryWrapper<DistFinanceSettlement>()
            .in(DistFinanceSettlement::getSettlementStatus, "draft", "confirmed")));
        result.setPendingWithdrawalCount(withdrawalMapper.selectCount(new LambdaQueryWrapper<DistFinanceWithdrawal>()
            .in(DistFinanceWithdrawal::getAuditStatus, "pending", "approved")));
        result.setEquityGrantCount(equityGrantService.count());
        DistReportOverviewVO report = reportCenterService.getOverview(new DistReportQueryDTO());
        BigDecimal revenue = MoneyUtils.zeroIfNull(report.getNewCarSalesAmount())
            .add(MoneyUtils.zeroIfNull(report.getInsurancePremiumAmount()))
            .add(MoneyUtils.zeroIfNull(report.getAccessorySalesAmount()))
            .add(MoneyUtils.zeroIfNull(report.getChargingRevenue()))
            .add(MoneyUtils.zeroIfNull(report.getAfterSaleRevenue()));
        BigDecimal cashExpense = BigDecimal.valueOf(ledgers.stream()
            // 已冲正来源只保留审计痕迹，不属于仍应承担的现金支出。
            .filter(item -> !"reversed".equals(item.getLedgerStatus()))
            .filter(item -> TYPE_COMMISSION.equals(item.getLedgerType()) || TYPE_DELIVERY.equals(item.getLedgerType()))
            .mapToLong(item -> item.getAmountCents() == null ? 0L : item.getAmountCents()).sum())
            .movePointLeft(2).setScale(2, RoundingMode.HALF_UP);
        result.setTotalRevenueYuan(revenue.setScale(2, RoundingMode.HALF_UP));
        result.setCashExpenseYuan(cashExpense);
        result.setCashNetRevenueYuan(revenue.subtract(cashExpense).setScale(2, RoundingMode.HALF_UP));
        result.setCashCaliberRemark("现金台账仅包含已归属的推荐收益与交付服务费；股权期权按独立权益台账统计。");
        return result;
    }

    @Override
    public FinanceReconciliationVO getReconciliation(LocalDate beginDate, LocalDate endDate) {
        LocalDate end = endDate == null ? LocalDate.now() : endDate;
        LocalDate begin = beginDate == null ? end.withDayOfMonth(1) : beginDate;
        if (begin.isAfter(end)) {
            throw new ServiceException("对账开始日期不能晚于结束日期");
        }
        LocalDateTime beginTime = begin.atStartOfDay();
        LocalDateTime endTimeExclusive = end.plusDays(1).atStartOfDay();
        List<DistFinanceLedger> ledgers = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .ge(DistFinanceLedger::getOccurredTime, beginTime)
            .lt(DistFinanceLedger::getOccurredTime, endTimeExclusive));
        DistReportQueryDTO reportQuery = new DistReportQueryDTO();
        reportQuery.setBeginDate(begin.toString());
        reportQuery.setEndDate(end.toString());
        DistReportOverviewVO report = reportCenterService.getOverview(reportQuery);
        BigDecimal revenue = MoneyUtils.zeroIfNull(report.getNewCarSalesAmount())
            .add(MoneyUtils.zeroIfNull(report.getInsurancePremiumAmount()))
            .add(MoneyUtils.zeroIfNull(report.getAccessorySalesAmount()))
            .add(MoneyUtils.zeroIfNull(report.getChargingRevenue()))
            .add(MoneyUtils.zeroIfNull(report.getAfterSaleRevenue()));
        FinanceReconciliationVO result = new FinanceReconciliationVO();
        result.setPeriodLabel(begin + " 至 " + end);
        result.setBusinessRevenueYuan(revenue.setScale(2, RoundingMode.HALF_UP));
        result.setLedgerCount((long) ledgers.size());
        result.setAvailableAmountCents(sumByStatus(ledgers, STATUS_AVAILABLE));
        result.setSettlingAmountCents(sumByStatus(ledgers, STATUS_SETTLING));
        result.setSettledAmountCents(sumByStatus(ledgers, STATUS_SETTLED));
        result.setWithdrawingAmountCents(sumByStatus(ledgers, STATUS_WITHDRAWING));
        result.setWithdrawnAmountCents(sumByStatus(ledgers, STATUS_WITHDRAWN));
        result.setReversedAmountCents(sumByStatus(ledgers, "reversed"));
        result.setReversedLedgerCount(ledgers.stream().filter(item -> "reversed".equals(item.getLedgerStatus())).count());
        result.setCashExpenseCents(ledgers.stream().filter(item -> !"reversed".equals(item.getLedgerStatus()))
            .mapToLong(item -> item.getAmountCents() == null ? 0L : item.getAmountCents()).sum());
        return result;
    }

    @Override
    public IPage<FinanceLedgerVO> listLedger(FinanceLedgerQueryDTO query) {
        FinanceLedgerQueryDTO safeQuery = query == null ? new FinanceLedgerQueryDTO() : query;
        Page<DistFinanceLedger> page = new Page<>(PageUtils.normalizePageNum(safeQuery.getPageNum()),
            PageUtils.normalizePageSize(safeQuery.getPageSize(), 20, 200));
        LambdaQueryWrapper<DistFinanceLedger> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(StringUtils.isNotEmpty(safeQuery.getLedgerType()), DistFinanceLedger::getLedgerType, safeQuery.getLedgerType());
        wrapper.eq(StringUtils.isNotEmpty(safeQuery.getLedgerStatus()), DistFinanceLedger::getLedgerStatus, safeQuery.getLedgerStatus());
        wrapper.eq(safeQuery.getBeneficiaryUserId() != null, DistFinanceLedger::getBeneficiaryUserId, safeQuery.getBeneficiaryUserId());
        wrapper.ge(safeQuery.getBeginTime() != null, DistFinanceLedger::getOccurredTime, safeQuery.getBeginTime());
        wrapper.le(safeQuery.getEndTime() != null, DistFinanceLedger::getOccurredTime, safeQuery.getEndTime());
        wrapper.orderByDesc(DistFinanceLedger::getOccurredTime).orderByDesc(DistFinanceLedger::getId);
        return ledgerMapper.selectPage(page, wrapper).convert(item -> copyTo(item, FinanceLedgerVO::new));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverseLedger(Long id, FinanceLedgerReverseDTO dto) {
        DistFinanceLedger ledger = ledgerMapper.selectById(id);
        if (ledger == null) {
            throw new ServiceException("财务台账不存在");
        }
        if (!List.of(STATUS_AVAILABLE, STATUS_SETTLED, STATUS_WITHDRAWN).contains(ledger.getLedgerStatus())) {
            throw new ServiceException("仅可结算、已结算或已提现台账允许冲正");
        }
        if (ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getId, id)
            .eq(DistFinanceLedger::getLedgerStatus, ledger.getLedgerStatus())
            .set(DistFinanceLedger::getLedgerStatus, "reversed")
            .set(DistFinanceLedger::getReversalReason, dto.getReason().trim())
            .set(DistFinanceLedger::getReversedBy, SecurityUtils.getUsername())
            .set(DistFinanceLedger::getReversedTime, LocalDateTime.now())
            .set(DistFinanceLedger::getUpdateBy, SecurityUtils.getUsername())) != 1) {
            throw new ServiceException("台账状态已变化，请刷新后重试");
        }
    }

    @Override
    public IPage<FinanceSettlementVO> listSettlement(Integer pageNum, Integer pageSize) {
        IPage<DistFinanceSettlement> page = settlementMapper.selectPage(
            new Page<>(PageUtils.normalizePageNum(pageNum), PageUtils.normalizePageSize(pageSize, 20, 200)),
            new LambdaQueryWrapper<DistFinanceSettlement>().orderByDesc(DistFinanceSettlement::getCreateTime));
        return page.convert(item -> copyTo(item, FinanceSettlementVO::new));
    }

    @Override
    public IPage<FinanceWithdrawalVO> listWithdrawal(Integer pageNum, Integer pageSize) {
        IPage<DistFinanceWithdrawal> page = withdrawalMapper.selectPage(
            new Page<>(PageUtils.normalizePageNum(pageNum), PageUtils.normalizePageSize(pageSize, 20, 200)),
            new LambdaQueryWrapper<DistFinanceWithdrawal>().orderByDesc(DistFinanceWithdrawal::getCreateTime));
        return page.convert(item -> copyTo(item, FinanceWithdrawalVO::new));
    }

    private <T> T copyTo(Object source, Supplier<T> targetFactory) {
        T target = targetFactory.get();
        BeanUtils.copyProperties(source, target);
        return target;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createSettlement(FinanceSettlementCreateDTO dto) {
        List<DistFinanceLedger> ledgers = loadLedgers(dto.getLedgerIds(), STATUS_AVAILABLE);
        DistFinanceLedger first = ledgers.get(0);
        ensureSameBeneficiaryAndType(ledgers, first);
        long amount = sumAmount(ledgers);
        if (amount <= 0) {
            throw new ServiceException("结算金额必须大于0");
        }
        DistFinanceSettlement settlement = new DistFinanceSettlement();
        settlement.setSettlementNo("FS" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
        settlement.setBeneficiaryUserId(first.getBeneficiaryUserId());
        settlement.setBeneficiaryName(first.getBeneficiaryName());
        settlement.setLedgerType(first.getLedgerType());
        settlement.setTotalAmountCents(amount);
        settlement.setLedgerCount(ledgers.size());
        settlement.setSettlementStatus("draft");
        settlement.setPeriodStart(dto.getPeriodStart());
        settlement.setPeriodEnd(dto.getPeriodEnd());
        settlement.setRemark(dto.getRemark());
        settlement.setCreateBy(SecurityUtils.getUsername());
        settlementMapper.insert(settlement);
        for (DistFinanceLedger ledger : ledgers) {
            assignSettlement(ledger.getId(), settlement.getId(), STATUS_SETTLING);
        }
        return settlement.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void auditSettlement(Long id, FinanceAuditDTO dto) {
        DistFinanceSettlement settlement = requireSettlement(id);
        String action = dto.getAction().trim().toLowerCase();
        String expectedStatus = settlement.getSettlementStatus();
        String targetStatus;
        if ("confirm".equals(action) && "draft".equals(settlement.getSettlementStatus())) {
            /*
             * 佣金及来源台账属于结算流程产生的财务数据，不能由概览、对账或列表查询被动写入。
             * 确认结算单前统一同步，既使本次结算可选择到最新业务收入，也保证写入与状态流转处于同一事务中。
             */
            // 当前方法已经处于结算审核事务中，直接调用内部同步逻辑，避免依赖同类调用无法触发的 AOP 代理。
            financeCommissionSyncService.syncSourceLedgers();
            targetStatus = "confirmed";
        } else if ("pay".equals(action) && "confirmed".equals(settlement.getSettlementStatus())) {
            assertSettlementSourcesEligible(id);
            targetStatus = "paid";
        } else if ("cancel".equals(action) && ("draft".equals(settlement.getSettlementStatus()) || "confirmed".equals(settlement.getSettlementStatus()))) {
            targetStatus = "cancelled";
        } else {
            throw new ServiceException("当前结算单不支持该操作");
        }
        if ("pay".equals(action)) {
            requirePaymentVoucher(dto);
        }

        LambdaUpdateWrapper<DistFinanceSettlement> update = new LambdaUpdateWrapper<DistFinanceSettlement>()
            .eq(DistFinanceSettlement::getId, id)
            .eq(DistFinanceSettlement::getSettlementStatus, expectedStatus)
            .set(DistFinanceSettlement::getSettlementStatus, targetStatus)
            .set(DistFinanceSettlement::getRemark, dto.getRemark())
            .set(DistFinanceSettlement::getUpdateBy, SecurityUtils.getUsername());
        LocalDateTime operatedTime = LocalDateTime.now();
        if ("confirm".equals(action)) {
            update.set(DistFinanceSettlement::getConfirmedBy, SecurityUtils.getUsername())
                .set(DistFinanceSettlement::getConfirmedTime, operatedTime);
        } else if ("pay".equals(action)) {
            update.set(DistFinanceSettlement::getPaidBy, SecurityUtils.getUsername())
                .set(DistFinanceSettlement::getPaidTime, operatedTime)
                .set(DistFinanceSettlement::getPaymentVoucherNo, dto.getPaymentVoucherNo().trim())
                .set(DistFinanceSettlement::getPaymentChannel, trimToNull(dto.getPaymentChannel()));
        }
        /*
         * 审核请求可能并发到达。只有数据库中的状态仍等于本次读取到的旧状态时才允许迁移，
         * 否则后到请求会覆盖先到请求，并可能把已经释放的台账挂在“已确认”单据下。
         */
        if (settlementMapper.update(null, update) != 1) {
            throw new ServiceException("结算单状态已变化，请刷新后重试");
        }
        if ("pay".equals(action)) {
            updateSettlementLedgers(id, STATUS_SETTLED);
        } else if ("cancel".equals(action)) {
            releaseSettlementLedgers(id);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createWithdrawal(FinanceWithdrawalCreateDTO dto) {
        List<DistFinanceLedger> ledgers = loadLedgers(dto.getLedgerIds(), STATUS_SETTLED);
        Long withdrawThresholdCents = deliveryRuleConfigService.getConfig().getWithdrawThresholdCents();
        if (withdrawThresholdCents != null && dto.getApplyAmountCents() < withdrawThresholdCents) {
            throw new ServiceException("提现金额未达到当前提现门槛");
        }
        if (ledgers.stream().anyMatch(item -> !dto.getApplicantUserId().equals(item.getBeneficiaryUserId()))) {
            throw new ServiceException("提现台账必须归属同一申请人");
        }
        if (sumAmount(ledgers) != dto.getApplyAmountCents()) {
            throw new ServiceException("提现金额必须与选中已结算台账金额一致");
        }
        DistFinanceWithdrawal withdrawal = new DistFinanceWithdrawal();
        withdrawal.setWithdrawalNo("FW" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
        withdrawal.setApplicantUserId(dto.getApplicantUserId());
        withdrawal.setApplicantName(ledgers.get(0).getBeneficiaryName());
        DistUserBankCard bankCard = distUserBankCardService.getCurrentBankCardEntity(dto.getApplicantUserId());
        if (bankCard != null) {
            // 提现单冻结当前银行卡快照；用户后续换卡不能改变已经进入审核流程的收款账户。
            withdrawal.setBankCardId(bankCard.getId());
            withdrawal.setBankName(bankCard.getBankName());
            withdrawal.setBankCardCiphertext(bankCard.getBankCardCiphertext());
            withdrawal.setCardHolder(bankCard.getCardHolder());
        }
        withdrawal.setApplyAmountCents(dto.getApplyAmountCents());
        withdrawal.setAuditStatus("pending");
        withdrawal.setRemark(dto.getRemark());
        withdrawal.setCreateBy(SecurityUtils.getUsername());
        withdrawalMapper.insert(withdrawal);
        for (DistFinanceLedger ledger : ledgers) {
            assignWithdrawal(ledger.getId(), withdrawal.getId(), STATUS_WITHDRAWING);
        }
        return withdrawal.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void auditWithdrawal(Long id, FinanceAuditDTO dto) {
        DistFinanceWithdrawal withdrawal = withdrawalMapper.selectById(id);
        if (withdrawal == null) {
            throw new ServiceException("提现申请不存在");
        }
        String action = dto.getAction().trim().toLowerCase();
        String expectedStatus = withdrawal.getAuditStatus();
        String targetStatus;
        if ("approve".equals(action) && "pending".equals(withdrawal.getAuditStatus())) {
            targetStatus = "approved";
        } else if ("reject".equals(action) && "pending".equals(withdrawal.getAuditStatus())) {
            targetStatus = "rejected";
        } else if ("pay".equals(action) && "approved".equals(withdrawal.getAuditStatus())) {
            targetStatus = "paid";
        } else {
            throw new ServiceException("当前提现申请不支持该操作");
        }
        if ("pay".equals(action)) {
            requirePaymentVoucher(dto);
        }

        LambdaUpdateWrapper<DistFinanceWithdrawal> update = new LambdaUpdateWrapper<DistFinanceWithdrawal>()
            .eq(DistFinanceWithdrawal::getId, id)
            .eq(DistFinanceWithdrawal::getAuditStatus, expectedStatus)
            .set(DistFinanceWithdrawal::getAuditStatus, targetStatus)
            .set(DistFinanceWithdrawal::getAuditRemark, dto.getRemark())
            .set(DistFinanceWithdrawal::getUpdateBy, SecurityUtils.getUsername());
        LocalDateTime operatedTime = LocalDateTime.now();
        if ("approve".equals(action) || "reject".equals(action)) {
            update.set(DistFinanceWithdrawal::getAuditBy, SecurityUtils.getUsername())
                .set(DistFinanceWithdrawal::getAuditTime, operatedTime);
        } else if ("pay".equals(action)) {
            update.set(DistFinanceWithdrawal::getPaidBy, SecurityUtils.getUsername())
                .set(DistFinanceWithdrawal::getPaidTime, operatedTime)
                .set(DistFinanceWithdrawal::getPaymentVoucherNo, dto.getPaymentVoucherNo().trim())
                .set(DistFinanceWithdrawal::getPaymentChannel, trimToNull(dto.getPaymentChannel()));
        }
        /* 提现审核同样使用旧状态作为 CAS 条件，保证审核结论与后续台账动作来自同一次成功迁移。 */
        if (withdrawalMapper.update(null, update) != 1) {
            throw new ServiceException("提现申请状态已变化，请刷新后重试");
        }
        if ("reject".equals(action)) {
            releaseWithdrawalLedgers(id);
        } else if ("pay".equals(action)) {
            updateWithdrawalLedgers(id, STATUS_WITHDRAWN);
        }
    }

    private List<DistFinanceLedger> loadLedgers(Collection<Long> ids, String expectedStatus) {
        if (ids == null || ids.isEmpty() || ids.stream().anyMatch(item -> item == null)) {
            throw new ServiceException("台账选择不合法");
        }
        List<DistFinanceLedger> ledgers = ledgerMapper.selectBatchIds(ids);
        if (ledgers.size() != ids.stream().distinct().count() || ledgers.stream().anyMatch(item -> !expectedStatus.equals(item.getLedgerStatus()))) {
            throw new ServiceException("存在状态不允许操作的台账记录");
        }
        return ledgers;
    }

    private void ensureSameBeneficiaryAndType(List<DistFinanceLedger> ledgers, DistFinanceLedger first) {
        if (ledgers.stream().anyMatch(item -> !first.getBeneficiaryUserId().equals(item.getBeneficiaryUserId())
            || !first.getLedgerType().equals(item.getLedgerType()))) {
            throw new ServiceException("一张结算单只能包含同一对象、同一账目类型的台账");
        }
    }

    private DistFinanceSettlement requireSettlement(Long id) {
        DistFinanceSettlement settlement = settlementMapper.selectById(id);
        if (settlement == null) {
            throw new ServiceException("结算单不存在");
        }
        return settlement;
    }

    private void updateLedgerStatus(Long ledgerId, String status) {
        ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getId, ledgerId).set(DistFinanceLedger::getLedgerStatus, status));
    }

    private void updateSettlementLedgers(Long settlementId, String status) {
        ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getSettlementId, settlementId)
            .set(DistFinanceLedger::getLedgerStatus, status));
    }

    /** 取消草稿或确认中的结算单时，恢复候选台账并释放结算关联，以便重新编制结算单。 */
    private void releaseSettlementLedgers(Long settlementId) {
        ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getSettlementId, settlementId)
            .eq(DistFinanceLedger::getLedgerStatus, STATUS_SETTLING)
            .set(DistFinanceLedger::getSettlementId, null)
            .set(DistFinanceLedger::getLedgerStatus, STATUS_AVAILABLE));
    }

    private void updateWithdrawalLedgers(Long withdrawalId, String status) {
        ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getWithdrawalId, withdrawalId)
            .set(DistFinanceLedger::getLedgerStatus, status));
    }

    /** 驳回提现后必须释放申请关联，否则台账虽恢复已结算状态却无法再次申请提现。 */
    private void releaseWithdrawalLedgers(Long withdrawalId) {
        ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getWithdrawalId, withdrawalId)
            .eq(DistFinanceLedger::getLedgerStatus, STATUS_WITHDRAWING)
            .set(DistFinanceLedger::getWithdrawalId, null)
            .set(DistFinanceLedger::getLedgerStatus, STATUS_SETTLED));
    }

    /** 付款是不可逆资金动作，付款前再次验证结算单内的每条来源没有被取消、退款或冲正。 */
    private void assertSettlementSourcesEligible(Long settlementId) {
        List<DistFinanceLedger> ledgers = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getSettlementId, settlementId));
        if (ledgers.isEmpty()
            || ledgers.stream().anyMatch(item -> !financeCommissionSyncService.isSourceEligible(item))) {
            throw new ServiceException("结算单存在已失效来源，不能登记付款，请取消结算单后重新核算");
        }
    }

    private void assignSettlement(Long ledgerId, Long settlementId, String status) {
        int updated = ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getId, ledgerId)
            .eq(DistFinanceLedger::getLedgerStatus, STATUS_AVAILABLE)
            .isNull(DistFinanceLedger::getSettlementId)
            .set(DistFinanceLedger::getSettlementId, settlementId)
            .set(DistFinanceLedger::getLedgerStatus, status));
        if (updated != 1) {
            throw new ServiceException("台账状态已变化，请重新选择后结算");
        }
    }

    private void assignWithdrawal(Long ledgerId, Long withdrawalId, String status) {
        int updated = ledgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getId, ledgerId)
            .eq(DistFinanceLedger::getLedgerStatus, STATUS_SETTLED)
            .isNull(DistFinanceLedger::getWithdrawalId)
            .set(DistFinanceLedger::getWithdrawalId, withdrawalId)
            .set(DistFinanceLedger::getLedgerStatus, status));
        if (updated != 1) {
            throw new ServiceException("台账状态已变化，请重新选择后提现");
        }
    }

    private long sumByStatus(List<DistFinanceLedger> ledgers, String status) {
        return ledgers.stream().filter(item -> status.equals(item.getLedgerStatus())).mapToLong(item -> item.getAmountCents() == null ? 0L : item.getAmountCents()).sum();
    }

    private long sumAmount(List<DistFinanceLedger> ledgers) {
        return ledgers.stream().mapToLong(item -> item.getAmountCents() == null ? 0L : item.getAmountCents()).sum();
    }

    private void requirePaymentVoucher(FinanceAuditDTO dto) {
        if (StringUtils.isEmpty(trimToNull(dto.getPaymentVoucherNo()))) {
            throw new ServiceException("登记付款必须填写付款凭证号");
        }
    }

    private String trimToNull(String value) {
        if (StringUtils.isEmpty(value)) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

}
