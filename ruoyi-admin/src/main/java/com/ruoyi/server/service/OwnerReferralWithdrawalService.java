package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.DistFinanceLedger;
import com.ruoyi.server.entity.domain.DistFinanceWithdrawal;
import com.ruoyi.server.entity.domain.DistFinanceWithdrawalItem;
import com.ruoyi.server.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.domain.DistUserBankCard;
import com.ruoyi.server.entity.dto.AppReferralWithdrawalCreateDTO;
import com.ruoyi.server.entity.dto.FinanceWithdrawalCreateDTO;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.entity.vo.AppReferralIncomeVO;
import com.ruoyi.server.entity.vo.AppReferralWithdrawalVO;
import com.ruoyi.server.mapper.DistFinanceLedgerMapper;
import com.ruoyi.server.mapper.DistFinanceWithdrawalItemMapper;
import com.ruoyi.server.mapper.DistFinanceWithdrawalMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.DateUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 车主推广收益钱包与指定金额提现。 */
@Service
@RequiredArgsConstructor
public class OwnerReferralWithdrawalService {
    private static final Set<String> OCCUPIED = Set.of("reserved", "paid");

    private final IDistReferralIncomeDetailService incomeService;
    private final DistFinanceLedgerMapper ledgerMapper;
    private final DistFinanceWithdrawalMapper withdrawalMapper;
    private final DistFinanceWithdrawalItemMapper itemMapper;
    private final IDistUserBankCardService bankCardService;
    private final IDeliveryRuleConfigService ruleConfigService;
    private final IDistFinanceCenterService financeCenterService;
    private final IDistUserService distUserService;
    @Autowired
    private CommissionRecoveryService commissionRecoveryService;
    @Autowired
    private WithdrawalRequestConsistencyService withdrawalConsistency;
    @Autowired
    private MoneyPayoutHistoryService payoutHistory;
    public AppReferralIncomeVO.WalletVO wallet(Long userId) {
        List<DistReferralIncomeDetail> incomes = incomeService.list(
            new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .eq(DistReferralIncomeDetail::getUserId, userId));
        long frozen = sumIncome(incomes, "pending");
        // 收益明细只补足尚未生成台账的冻结奖励；交付后的可提现资格必须以财务台账为准，
        // 让车主、代理、业务员和店长都遵循“财务付款后才可提现”的同一资金规则。
        List<DistFinanceLedger> referralLedgers = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getBeneficiaryUserId, userId)
            .eq(DistFinanceLedger::getSourceType, "referral_income")
            .ne(DistFinanceLedger::getLedgerStatus, "reversed")
            .gt(DistFinanceLedger::getAmountCents, 0L));
        List<ReferralWithdrawalGroup> withdrawableGroups = loadWithdrawableGroups(userId, false);
        long awaitingSettlement = sumLedger(referralLedgers, "available");
        long settling = sumLedger(referralLedgers, "settling");
        long settled = withdrawableGroups.stream().mapToLong(ReferralWithdrawalGroup::netAmountCents).sum();
        ReferralWithdrawalAmounts withdrawalAmounts = calculateReferralWithdrawalAmounts(userId);
        long withdrawing = withdrawalAmounts.withdrawingAmountCents();
        long withdrawn = withdrawalAmounts.withdrawnAmountCents();
        long threshold = value(ruleConfigService.getConfig().getWithdrawThresholdCents());
        return AppReferralIncomeVO.WalletVO.builder()
            .frozenAmountCents(frozen)
            .awaitingSettlementAmountCents(awaitingSettlement)
            .settlingAmountCents(settling)
            .pendingFinanceAmountCents(awaitingSettlement + settling)
            .withdrawableAmountCents(settled)
            // 兼容旧客户端字段；语义已统一为财务付款后的可提现金额。
            .availableAmountCents(settled)
            .withdrawingAmountCents(withdrawing)
            .withdrawnAmountCents(withdrawn)
            .settledTotalAmountCents(settled + withdrawing + withdrawn)
            // 累计收益按台账原始状态累计，不能把部分提现分配再次加到总额里。
            .totalAmountCents(frozen + awaitingSettlement + settling + settled + withdrawing + withdrawn)
            .withdrawThresholdCents(threshold)
            .bankCard(bankCardService.getCurrentBankCard(userId))
            .hasPendingWithdrawal(withdrawing > 0L)
            .build();
    }

    @Transactional(rollbackFor = Exception.class)
    public AppReferralWithdrawalVO create(Long userId, AppReferralWithdrawalCreateDTO dto) {
        assertUnifiedWithdrawalRole(userId);
        if (dto == null || dto.getAmountCents() == null || dto.getAmountCents() <= 0L) {
            throw new ServiceException("提现金额必须大于0");
        }
        String requestId = dto.getIdempotencyKey() == null ? null : dto.getIdempotencyKey().trim();
        if (requestId == null || requestId.isEmpty()) {
            throw new ServiceException("提现幂等键不能为空");
        }
        // DTO 已经以“分”为整数接收金额，这里再次限制范围，避免异常客户端传入
        // 溢出值导致财务台账分配出现负数或超大金额。
        if (dto.getAmountCents() > 1_000_000_000_000L) {
            throw new ServiceException("提现金额超出系统允许范围");
        }
        DistFinanceWithdrawal existing = findByRequest(userId, requestId);
        if (existing != null) return toVO(requireSameRequest(existing, userId, dto));
        if (commissionRecoveryService != null) {
            commissionRecoveryService.assertNoPendingRecovery(userId, CommissionRecoveryService.WALLET_DIRECT_REFERRAL);
        }
        long threshold = value(ruleConfigService.getConfig().getWithdrawThresholdCents());
        if (dto.getAmountCents() < threshold) throw new ServiceException("提现金额未达到最低提现金额");
        DistUserBankCard bankCard = bankCardService.getCurrentBankCardEntity(userId);
        if (com.ruoyi.server.enums.WithdrawalPayoutChannel.fromValue(dto.getPayoutChannel()) == com.ruoyi.server.enums.WithdrawalPayoutChannel.BANK_TRANSFER
            && (bankCard == null || !bankCard.getId().equals(dto.getBankCardId()))) {
            throw new ServiceException("收款银行卡已变化，请刷新后重试");
        }

        // 先把刚解冻的推荐收益同步为财务台账。代理仅可锁定财务已结算的台账，
        // 不能在 available（待结算）阶段绕过财务结算付款。
        financeCenterService.syncBusinessLedgers();
        List<ReferralWithdrawalGroup> groups = loadWithdrawableGroups(userId, true);
        // 区域分红、门店等其他来源的在途提现不阻止个人推广奖励钱包；同幂等键重试返回原申请。
        DistFinanceWithdrawal currentRequest = withdrawalMapper.selectByUserAndRequestForUpdate(userId, requestId);
        if (currentRequest != null) return toVO(requireSameRequest(currentRequest, userId, dto));
        if (withdrawalMapper.selectPendingReferralIncomeWithdrawalForUpdate(userId) != null) {
            throw new ServiceException("已有个人推广奖励提现正在处理中");
        }
        long available = groups.stream().mapToLong(ReferralWithdrawalGroup::netAmountCents).sum();
        if (dto.getAmountCents() > available) throw new BalanceChangedException(available);
        // 分组金额已经扣除绑定到该组正向收益的追偿；财务入口只需附加这些正向来源对应的负向台账。
        List<Long> ledgerIds = selectCompleteGroups(groups, dto.getAmountCents());
        FinanceWithdrawalCreateDTO financeDto = new FinanceWithdrawalCreateDTO();
        financeDto.setApplicantUserId(userId);
        financeDto.setApplyAmountCents(dto.getAmountCents());
        financeDto.setLedgerIds(ledgerIds);
        financeDto.setClientRequestId(requestId);
        financeDto.setPayoutChannel(dto.getPayoutChannel());
        financeDto.setPayoutAccountId(dto.getPayoutAccountId());
        // 复用通用提现事务，保证收益和同结算单的负向税款一起冻结、驳回释放和付款核销。
        Long withdrawalId = financeCenterService.createWithdrawal(financeDto);
        return toVO(withdrawalMapper.selectById(withdrawalId));
    }

    public Page<AppReferralWithdrawalVO> history(Long userId, Integer pageNum, Integer pageSize) {
        int current = pageNum == null || pageNum < 1 ? 1 : pageNum;
        int size = pageSize == null ? 20 : Math.min(Math.max(pageSize, 1), 100);
        IPage<DistFinanceWithdrawal> page = withdrawalMapper.selectReferralIncomeWithdrawalPage(
            new Page<>(current, size), userId, "all");
        Page<AppReferralWithdrawalVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(page.getRecords().stream().map(this::toVO).toList());
        payoutHistory.enrich(page.getRecords(), result.getRecords());
        return result;
    }

    private DistFinanceWithdrawal findByRequest(Long userId, String requestId) {
        return withdrawalMapper.selectOne(new LambdaQueryWrapper<DistFinanceWithdrawal>()
            .eq(DistFinanceWithdrawal::getApplicantUserId, userId)
            .eq(DistFinanceWithdrawal::getClientRequestId, requestId)
            .last("LIMIT 1"), false);
    }

    private DistFinanceWithdrawal requireSameRequest(DistFinanceWithdrawal existing, Long userId, AppReferralWithdrawalCreateDTO dto) {
        return withdrawalConsistency.requireSame(existing, userId, dto.getAmountCents(), dto.getPayoutChannel(),
            dto.getBankCardId(), dto.getPayoutAccountId(), WithdrawalRequestConsistencyService.Wallet.REFERRAL);
    }

    private Map<Long, Long> occupiedAmounts(List<DistFinanceLedger> ledgers) {
        if (ledgers.isEmpty()) return Map.of();
        List<Long> ids = ledgers.stream().map(DistFinanceLedger::getId).toList();
        Map<Long, Long> result = new HashMap<>();
        itemMapper.selectList(new LambdaQueryWrapper<DistFinanceWithdrawalItem>()
            .in(DistFinanceWithdrawalItem::getLedgerId, ids)
            .in(DistFinanceWithdrawalItem::getAllocationStatus, OCCUPIED))
            .forEach(item -> result.merge(item.getLedgerId(), value(item.getAllocatedAmountCents()), Long::sum));
        return result;
    }

    /**
     * 个人推广钱包不能把结算单拆开：每组包含所有正向推荐收益和同 settlementId 的负向税款。
     * 若财务把其他来源混入同一结算单，本钱包不展示该组，避免把普通佣金误当推广奖励提现。
     */
    private List<ReferralWithdrawalGroup> loadWithdrawableGroups(Long userId, boolean forUpdate) {
        List<DistFinanceLedger> grossLedgers = forUpdate
            ? ledgerMapper.selectSettledReferralWithdrawableForUpdate(userId)
            : ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getBeneficiaryUserId, userId)
                .eq(DistFinanceLedger::getSourceType, "referral_income")
                .eq(DistFinanceLedger::getLedgerStatus, "settled")
                .isNull(DistFinanceLedger::getWithdrawalId)
                .gt(DistFinanceLedger::getAmountCents, 0L));
        List<DistFinanceLedger> eligibleGross = retainCompleteDirectReferralPairs(grossLedgers).stream()
            .filter(item -> "settled".equals(item.getLedgerStatus()))
            .filter(item -> item.getWithdrawalId() == null)
            .toList();
        if (eligibleGross.isEmpty()) return List.of();

        Map<Long, DistFinanceLedger> eligibleById = new HashMap<>();
        for (DistFinanceLedger ledger : eligibleGross) eligibleById.put(ledger.getId(), ledger);
        Map<Long, List<DistFinanceLedger>> bySettlement = new LinkedHashMap<>();
        for (DistFinanceLedger ledger : eligibleGross) {
            if (ledger.getSettlementId() != null) {
                bySettlement.computeIfAbsent(ledger.getSettlementId(), ignored -> new ArrayList<>()).add(ledger);
            }
        }
        List<ReferralWithdrawalGroup> groups = new ArrayList<>();
        if (!bySettlement.isEmpty()) {
            List<DistFinanceLedger> settlementLedgers = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getBeneficiaryUserId, userId)
                .in(DistFinanceLedger::getSettlementId, bySettlement.keySet())
                .eq(DistFinanceLedger::getLedgerStatus, "settled")
                .isNull(DistFinanceLedger::getWithdrawalId));
            Map<Long, List<DistFinanceLedger>> allBySettlement = new LinkedHashMap<>();
            for (DistFinanceLedger ledger : settlementLedgers) {
                allBySettlement.computeIfAbsent(ledger.getSettlementId(), ignored -> new ArrayList<>()).add(ledger);
            }
            Map<Long, Long> occupied = occupiedAmounts(settlementLedgers);
            for (Map.Entry<Long, List<DistFinanceLedger>> entry : allBySettlement.entrySet()) {
                List<DistFinanceLedger> ledgers = entry.getValue();
                boolean onlyPromotionAndTax = ledgers.stream().allMatch(this::isPromotionGrossOrTax);
                boolean allGrossEligible = ledgers.stream()
                    .filter(item -> "referral_income".equals(item.getSourceType()) && value(item.getAmountCents()) > 0L)
                    .allMatch(item -> eligibleById.containsKey(item.getId()));
                boolean unoccupied = ledgers.stream()
                    .allMatch(item -> occupied.getOrDefault(item.getId(), 0L) == 0L);
                long net = ledgers.stream().mapToLong(item -> value(item.getAmountCents())).sum();
                if (onlyPromotionAndTax && allGrossEligible && unoccupied && net > 0L) {
                    groups.add(new ReferralWithdrawalGroup(entry.getKey(),
                        ledgers.stream().map(DistFinanceLedger::getId).toList(), net));
                }
            }
        }

        // 没有 settlementId 的历史记录没有税款台账，仍要求直推两笔奖励同时由本次提现冻结。
        Map<String, List<DistFinanceLedger>> legacyGroups = new LinkedHashMap<>();
        Map<Long, DistReferralIncomeDetail> incomeById = loadIncomeById(eligibleGross);
        for (DistFinanceLedger ledger : eligibleGross) {
            if (ledger.getSettlementId() != null) continue;
            DistReferralIncomeDetail income = incomeById.get(ledger.getSourceId());
            String key = income != null && "referral".equals(income.getBusinessType())
                && ("car_order_bonus".equals(income.getIncomeType()) || "car_delivery_bonus".equals(income.getIncomeType()))
                && income.getOrderId() != null && income.getUserId() != null
                    ? "legacy-order:" + income.getOrderId() + ":" + income.getUserId()
                    : "legacy-ledger:" + ledger.getId();
            legacyGroups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(ledger);
        }
        Map<Long, Long> legacyOccupied = occupiedAmounts(eligibleGross);
        for (List<DistFinanceLedger> ledgers : legacyGroups.values()) {
            boolean unoccupied = ledgers.stream().allMatch(item -> legacyOccupied.getOrDefault(item.getId(), 0L) == 0L);
            long net = ledgers.stream().mapToLong(item -> value(item.getAmountCents())).sum();
            if (unoccupied && net > 0L) {
                groups.add(new ReferralWithdrawalGroup(null, ledgers.stream().map(DistFinanceLedger::getId).toList(), net));
            }
        }
        if (commissionRecoveryService == null || groups.isEmpty()) return groups;
        return groups.stream().map(group -> {
            Map<Long, Long> offsets = commissionRecoveryService.offsetsBySourceLedgers(userId,
                CommissionRecoveryService.WALLET_DIRECT_REFERRAL, group.ledgerIds());
            long offsetCents = offsets.values().stream().mapToLong(Long::longValue).sum();
            return new ReferralWithdrawalGroup(group.settlementId(), group.ledgerIds(),
                group.netAmountCents() - offsetCents);
        }).filter(group -> group.netAmountCents() > 0L).toList();
    }

    private Map<Long, DistReferralIncomeDetail> loadIncomeById(List<DistFinanceLedger> ledgers) {
        List<Long> sourceIds = ledgers.stream().map(DistFinanceLedger::getSourceId)
            .filter(java.util.Objects::nonNull).distinct().toList();
        if (sourceIds.isEmpty()) return Map.of();
        Map<Long, DistReferralIncomeDetail> result = new HashMap<>();
        incomeService.list(new LambdaQueryWrapper<DistReferralIncomeDetail>()
            .in(DistReferralIncomeDetail::getId, sourceIds))
            .forEach(item -> result.put(item.getId(), item));
        return result;
    }

    private boolean isPromotionGrossOrTax(DistFinanceLedger ledger) {
        return ("referral_income".equals(ledger.getSourceType()) && value(ledger.getAmountCents()) > 0L)
            || ("settlement_tax".equals(ledger.getSourceType()) && value(ledger.getAmountCents()) < 0L);
    }

    /** 只允许按完整结算组组合申请，防止用户只提现税前收入而把税款留在台账。 */
    private List<Long> selectCompleteGroups(List<ReferralWithdrawalGroup> groups, long amountCents) {
        Map<Long, List<ReferralWithdrawalGroup>> combinations = new LinkedHashMap<>();
        combinations.put(0L, List.of());
        for (ReferralWithdrawalGroup group : groups) {
            List<Map.Entry<Long, List<ReferralWithdrawalGroup>>> current = new ArrayList<>(combinations.entrySet());
            for (Map.Entry<Long, List<ReferralWithdrawalGroup>> entry : current) {
                long total = entry.getKey() + group.netAmountCents();
                if (total > amountCents || combinations.containsKey(total)) continue;
                List<ReferralWithdrawalGroup> selected = new ArrayList<>(entry.getValue());
                selected.add(group);
                combinations.put(total, selected);
            }
        }
        List<ReferralWithdrawalGroup> selected = combinations.get(amountCents);
        if (selected == null || selected.isEmpty()) {
            throw new ServiceException("个人推广奖励需按完整结算单的税后净额申请提现");
        }
        return selected.stream().flatMap(group -> group.ledgerIds().stream()).toList();
    }

    /**
     * 历史数据可能曾只把一笔直推奖励标成 settled。提现候选必须等同订单的另一笔奖励也已
     * 财务付款，避免历史脏数据把“半组奖励”重新暴露到可提现余额。
     */
    private List<DistFinanceLedger> retainCompleteDirectReferralPairs(List<DistFinanceLedger> ledgers) {
        if (ledgers.isEmpty()) return ledgers;
        List<Long> sourceIds = ledgers.stream().filter(item -> "referral_income".equals(item.getSourceType()))
            .map(DistFinanceLedger::getSourceId).filter(java.util.Objects::nonNull).distinct().toList();
        if (sourceIds.isEmpty()) return ledgers;
        List<DistReferralIncomeDetail> selectedIncomes = incomeService.list(
            new LambdaQueryWrapper<DistReferralIncomeDetail>().in(DistReferralIncomeDetail::getId, sourceIds));
        List<DistReferralIncomeDetail> direct = selectedIncomes.stream()
            .filter(item -> "referral".equals(item.getBusinessType()))
            .filter(item -> "car_order_bonus".equals(item.getIncomeType()) || "car_delivery_bonus".equals(item.getIncomeType()))
            .filter(item -> item.getOrderId() != null && item.getUserId() != null).toList();
        if (direct.isEmpty()) return ledgers;
        List<DistReferralIncomeDetail> allPairIncomes = incomeService.list(new LambdaQueryWrapper<DistReferralIncomeDetail>()
            .eq(DistReferralIncomeDetail::getBusinessType, "referral")
            .in(DistReferralIncomeDetail::getIncomeType, "car_order_bonus", "car_delivery_bonus")
            .in(DistReferralIncomeDetail::getOrderId, direct.stream().map(DistReferralIncomeDetail::getOrderId).distinct().toList())
            .in(DistReferralIncomeDetail::getUserId, direct.stream().map(DistReferralIncomeDetail::getUserId).distinct().toList()));
        List<DistFinanceLedger> pairLedgers = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getSourceType, "referral_income")
            .in(DistFinanceLedger::getSourceId, allPairIncomes.stream().map(DistReferralIncomeDetail::getId).toList()));
        return ledgers.stream().filter(ledger -> {
            DistReferralIncomeDetail income = selectedIncomes.stream()
                .filter(item -> java.util.Objects.equals(item.getId(), ledger.getSourceId())).findFirst().orElse(null);
            if (income == null || !direct.contains(income)) return true;
            List<DistReferralIncomeDetail> pair = allPairIncomes.stream()
                .filter(item -> java.util.Objects.equals(item.getOrderId(), income.getOrderId()))
                .filter(item -> java.util.Objects.equals(item.getUserId(), income.getUserId())).toList();
            return pair.size() == 2 && pair.stream().allMatch(item -> pairLedgers.stream()
                .anyMatch(candidate -> java.util.Objects.equals(candidate.getSourceId(), item.getId())
                    && List.of("settled", "withdrawing", "withdrawn").contains(candidate.getLedgerStatus())));
        }).toList();
    }

    /**
     * 业务员直推收益统一由财务结算为 settled 后，进入“佣金提现”余额；
     * 不允许通过车主推广钱包在 available 阶段绕过该结算流程。
     */
    private void assertUnifiedWithdrawalRole(Long userId) {
        DistUser user = distUserService.getRequiredAppUser(userId);
        if (user.getRoleType() == DistUserRoleType.SALESMAN || user.getRoleType() == DistUserRoleType.STORE) {
            throw new ServiceException("业务员和店长直推收益须经财务结算后，在统一佣金提现中申请提现");
        }
    }

    /**
     * 个人推广奖励的钱包只扣减 referral_income 台账的 reserved/paid 分配；
     * 同账号的区域分红或门店提现单不在这个口径内。released 代表已驳回/取消，不再占用余额。
     */
    private ReferralWithdrawalAmounts calculateReferralWithdrawalAmounts(Long userId) {
        List<DistFinanceLedger> ledgers = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getBeneficiaryUserId, userId)
            .eq(DistFinanceLedger::getSourceType, "referral_income")
            .ne(DistFinanceLedger::getLedgerStatus, "reversed")
            .gt(DistFinanceLedger::getAmountCents, 0));
        if (ledgers.isEmpty()) return new ReferralWithdrawalAmounts(0L, 0L);
        List<DistFinanceLedger> recoveryOffsets = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
            .eq(DistFinanceLedger::getBeneficiaryUserId, userId)
            .eq(DistFinanceLedger::getLedgerType, "commission")
            .eq(DistFinanceLedger::getSourceType, "commission_recovery")
            .eq(DistFinanceLedger::getBusinessType, CommissionRecoveryService.WALLET_DIRECT_REFERRAL)
            .ne(DistFinanceLedger::getLedgerStatus, "reversed")
            .lt(DistFinanceLedger::getAmountCents, 0));
        if (!recoveryOffsets.isEmpty()) {
            ledgers = new ArrayList<>(ledgers);
            ledgers.addAll(recoveryOffsets);
        }
        List<Long> settlementIds = ledgers.stream().map(DistFinanceLedger::getSettlementId)
            .filter(java.util.Objects::nonNull).distinct().toList();
        if (!settlementIds.isEmpty()) {
            // 税款本身是负数台账；将它与正向收益的提现分配一起统计，钱包展示的在途/已提现才是税后净额。
            ledgers = new ArrayList<>(ledgers);
            ledgers.addAll(ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getBeneficiaryUserId, userId)
                .eq(DistFinanceLedger::getSourceType, "settlement_tax")
                .in(DistFinanceLedger::getSettlementId, settlementIds)
                .ne(DistFinanceLedger::getLedgerStatus, "reversed")));
        }
        List<Long> ledgerIds = ledgers.stream().map(DistFinanceLedger::getId).toList();
        List<DistFinanceWithdrawalItem> items = itemMapper.selectList(
            new LambdaQueryWrapper<DistFinanceWithdrawalItem>()
                .in(DistFinanceWithdrawalItem::getLedgerId, ledgerIds));
        Map<Long, Long> reserved = new HashMap<>();
        Map<Long, Long> paid = new HashMap<>();
        Set<Long> itemLedgerIds = new java.util.HashSet<>();
        for (DistFinanceWithdrawalItem item : items) {
            itemLedgerIds.add(item.getLedgerId());
            if ("reserved".equals(item.getAllocationStatus())) {
                reserved.merge(item.getLedgerId(), value(item.getAllocatedAmountCents()), Long::sum);
            } else if ("paid".equals(item.getAllocationStatus())) {
                paid.merge(item.getLedgerId(), value(item.getAllocatedAmountCents()), Long::sum);
            }
        }
        long withdrawing = reserved.values().stream().mapToLong(Long::longValue).sum();
        long withdrawn = paid.values().stream().mapToLong(Long::longValue).sum();
        List<Long> legacyWithdrawalIds = ledgers.stream()
            .filter(item -> !itemLedgerIds.contains(item.getId()) && item.getWithdrawalId() != null)
            .map(DistFinanceLedger::getWithdrawalId).distinct().toList();
        if (!legacyWithdrawalIds.isEmpty()) {
            Map<Long, DistFinanceWithdrawal> legacy = new HashMap<>();
            withdrawalMapper.selectBatchIds(legacyWithdrawalIds)
                .forEach(item -> legacy.put(item.getId(), item));
            for (DistFinanceLedger ledger : ledgers) {
                if (itemLedgerIds.contains(ledger.getId()) || ledger.getWithdrawalId() == null) continue;
                DistFinanceWithdrawal withdrawal = legacy.get(ledger.getWithdrawalId());
                if (withdrawal == null) continue;
                if ("pending".equals(withdrawal.getAuditStatus()) || "approved".equals(withdrawal.getAuditStatus())) {
                    withdrawing += value(ledger.getAmountCents());
                } else if ("paid".equals(withdrawal.getAuditStatus())) {
                    withdrawn += value(ledger.getAmountCents());
                }
            }
        }
        return new ReferralWithdrawalAmounts(withdrawing, withdrawn);
    }

    private long sumIncome(List<DistReferralIncomeDetail> incomes, String status) {
        return incomes.stream().filter(item -> status.equals(item.getIncomeStatus()))
            .mapToLong(item -> value(item.getAmountCents())).sum();
    }

    private long sumLedger(List<DistFinanceLedger> ledgers, String status) {
        return ledgers.stream().filter(item -> status.equals(item.getLedgerStatus()))
            .mapToLong(item -> value(item.getAmountCents())).sum();
    }

    private AppReferralWithdrawalVO toVO(DistFinanceWithdrawal item) {
        String statusText = switch (String.valueOf(item.getAuditStatus())) {
            case "pending" -> "待审核"; case "approved" -> "待付款";
            case "paid" -> "已到账"; case "rejected" -> "已驳回";
            case "cancelled" -> "已取消"; default -> "处理中";
        };
        String payoutStatus = item.getPayoutStatus() == null ? "not_started" : item.getPayoutStatus();
        String nextAction = "waiting_user_confirm".equals(payoutStatus) ? "confirm_wechat_receipt"
            : ("processing".equals(payoutStatus) ? "refresh_payout_status" : "none");
        return AppReferralWithdrawalVO.builder()
            .id(item.getId()).withdrawalNo(item.getWithdrawalNo())
            .amountCents(item.getApplyAmountCents()).status(item.getAuditStatus())
            .statusText(statusText).payoutChannel(item.getPayoutChannel()).payoutStatus(payoutStatus)
            .nextAction(nextAction).payoutExpiresAt(item.getPayoutExpiresAt()).bankName(item.getBankName()).cardHolder(item.getCardHolder())
            .createTime(DateUtils.toLocalDateTime(item.getCreateTime())).paidTime(item.getPaidTime())
            .auditRemark(item.getAuditRemark()).build();
    }

    private long value(Long amount) { return amount == null ? 0L : amount; }

    private record ReferralWithdrawalAmounts(long withdrawingAmountCents, long withdrawnAmountCents) { }

    private record ReferralWithdrawalGroup(Long settlementId, List<Long> ledgerIds, long netAmountCents) { }

    /** 提交瞬间余额变化时，让 App 同时拿到最新可用金额而不是只显示泛化错误。 */
    public static class BalanceChangedException extends RuntimeException {
        private final long availableCents;

        public BalanceChangedException(long availableCents) {
            super("可提现余额已变化，请核对后重新提交");
            this.availableCents = availableCents;
        }

        public long getAvailableCents() { return availableCents; }
    }
}
