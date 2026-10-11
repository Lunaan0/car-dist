package com.ruoyi.server.service;

import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.uuid.IdUtils;
import com.ruoyi.server.entity.domain.DistFinanceLedger;
import com.ruoyi.server.mapper.DistFinanceLedgerMapper;
import com.ruoyi.server.support.FinanceSensitiveAccessPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 佣金退款与失效归属的审核追偿，金额始终以分保存并由正向台账扣抵。 */
@Service
@RequiredArgsConstructor
public class CommissionRecoveryService {

    public static final String WALLET_HIERARCHY = "hierarchy";
    public static final String WALLET_DIRECT_REFERRAL = "direct_referral";

    private final JdbcTemplate jdbc;
    private final DistFinanceLedgerMapper ledgerMapper;
    private final FinanceSensitiveAccessPolicy accessPolicy;

    /** 退款事件只为已结算或已提现的普通佣金建待审债务；未结算流水由来源状态校验冲正。 */
    @Transactional(rollbackFor = Exception.class)
    public int onPaymentRefund(String sourceType, Long sourceId, String eventKey) {
        if (sourceType == null || sourceId == null || eventKey == null || eventKey.isBlank()) return 0;
        List<Map<String, Object>> ledgers = jdbc.queryForList(
            "SELECT * FROM dist_finance_ledger WHERE source_type=? AND source_id=? "
                + "AND ledger_type='commission' AND ledger_status IN ('settled','withdrawn','withdrawing') "
                + "AND beneficiary_user_id>0 ORDER BY id FOR UPDATE", sourceType, sourceId);
        int created = 0;
        for (Map<String, Object> ledger : ledgers) {
            // 区域代理佣金已有专用分红追偿台账；普通佣金追偿不得再为同一笔区域收益建债。
            if (isRegionalCommission(ledger.get("snapshot_json"))) continue;
            created += createPending(ledger, null, eventKey + ":" + number(ledger.get("id")),
                "退款事件待财务确认");
        }
        return created;
    }

    /** 订单取消或门店资格回滚时处理已入账的固定收益。 */
    @Transactional(rollbackFor = Exception.class)
    public int onAllocationInvalidated(Long allocationId, String eventKey, String reason) {
        if (allocationId == null || eventKey == null || eventKey.isBlank()) return 0;
        List<Map<String, Object>> rows = jdbc.queryForList(
            "SELECT l.*,a.order_id recovery_order_id FROM dist_finance_ledger l "
                + "JOIN dist_income_allocation a ON a.id=l.source_id WHERE l.source_type='income_allocation' "
                + "AND l.source_id=? AND l.ledger_status IN ('settled','withdrawn','withdrawing') FOR UPDATE", allocationId);
        int created = 0;
        for (Map<String, Object> ledger : rows) {
            ledger.put("order_id", ledger.get("recovery_order_id"));
            created += createPending(ledger, allocationId, eventKey + ":" + number(ledger.get("id")), reason);
        }
        return created;
    }

    /** 历史预检发现已付款异常收益时，保留原台账并建立可审核的追偿记录。 */
    @Transactional(rollbackFor = Exception.class)
    public int createHistoricalRecovery(Long ledgerId, String eventKey, String reason) {
        accessPolicy.assertFinanceAccess();
        DistFinanceLedger ledgerEntity = ledgerId == null ? null : ledgerMapper.selectById(ledgerId);
        if (ledgerEntity == null || !Set.of("settled", "withdrawn", "withdrawing").contains(ledgerEntity.getLedgerStatus())) {
            return 0;
        }
        Map<String, Object> ledger = new LinkedHashMap<>();
        ledger.put("id", ledgerEntity.getId());
        ledger.put("amount_cents", ledgerEntity.getAmountCents());
        ledger.put("beneficiary_user_id", ledgerEntity.getBeneficiaryUserId());
        ledger.put("source_type", ledgerEntity.getSourceType());
        ledger.put("source_id", ledgerEntity.getSourceId());
        ledger.put("snapshot_json", ledgerEntity.getSnapshotJson());
        Long orderId = ledgerEntity.getSourceId();
        if ("referral_income".equals(ledgerEntity.getSourceType())) {
            List<Map<String, Object>> income = jdbc.queryForList(
                "SELECT order_id FROM dist_referral_income_detail WHERE id=?", ledgerEntity.getSourceId());
            if (!income.isEmpty() && income.get(0).get("order_id") != null) {
                orderId = number(income.get(0).get("order_id"));
            }
        }
        ledger.put("order_id", orderId);
        return createPending(ledger,
            "income_allocation".equals(ledgerEntity.getSourceType()) ? ledgerEntity.getSourceId() : null,
            eventKey, reason);
    }

    /** 里程碑订单退款后、财务尚未确认追偿前重新达标时，撤销待审债务并恢复原奖励事实。 */
    @Transactional(rollbackFor = Exception.class)
    public boolean restorePendingAllocation(Long allocationId, String reason) {
        if (allocationId == null) return false;
        List<Map<String, Object>> rows = jdbc.queryForList(
            "SELECT r.id,r.original_ledger_id,l.ledger_status FROM dist_commission_recovery r "
                + "JOIN dist_finance_ledger l ON l.id=r.original_ledger_id "
                + "WHERE r.allocation_id=? AND r.recovery_status='pending' FOR UPDATE", allocationId);
        if (rows.isEmpty()) return false;
        for (Map<String, Object> row : rows) {
            jdbc.update("UPDATE dist_commission_recovery SET confirmed_amount_cents=0,recovery_status='waived',"
                    + "confirmed_reason=?,confirmed_by='commission-recovery',confirmed_time=NOW(),update_by='commission-recovery',update_time=NOW() "
                    + "WHERE id=? AND recovery_status='pending'", reason, row.get("id"));
            String ledgerStatus = String.valueOf(row.get("ledger_status"));
            if ("settled".equals(ledgerStatus) || "withdrawn".equals(ledgerStatus)) {
                jdbc.update("UPDATE dist_income_allocation SET allocation_status='settled',remark=?,update_by='commission-recovery',update_time=NOW() "
                    + "WHERE id=? AND benefit_type='store_milestone' AND allocation_status='reversed'",
                    reason, allocationId);
            }
        }
        return true;
    }

    private int createPending(Map<String, Object> ledger, Long allocationId, String eventKey, String reason) {
        long ledgerId = number(ledger.get("id"));
        long original = Math.abs(number(ledger.get("amount_cents")));
        if (ledgerId <= 0 || original == 0) return 0;
        String wallet = walletType(String.valueOf(ledger.get("source_type")));
        Object orderId = ledger.get("order_id") == null ? ledger.get("source_id") : ledger.get("order_id");
        if ("insurance_policy_commission".equals(ledger.get("source_type"))) {
            List<Long> sourceOrders = jdbc.query("SELECT order_id FROM car_insurance_policy WHERE id=?",
                (rs, rowNum) -> rs.getLong(1), ledger.get("source_id"));
            if (!sourceOrders.isEmpty()) orderId = sourceOrders.get(0);
        }
        List<Map<String, Object>> existing = jdbc.queryForList(
            "SELECT id FROM dist_commission_recovery WHERE event_key=? AND original_ledger_id=? LIMIT 1",
            eventKey, ledgerId);
        if (!existing.isEmpty()) return 0;
        long previouslySuggested = number(jdbc.queryForObject(
            "SELECT COALESCE(SUM(suggested_amount_cents),0) FROM dist_commission_recovery "
                + "WHERE original_ledger_id=? AND recovery_status<>'waived'", Long.class, ledgerId));
        long suggestion = Math.max(0L, original - previouslySuggested);
        if (suggestion == 0) return 0;
        jdbc.update("INSERT INTO dist_commission_recovery "
                + "(event_key,beneficiary_user_id,wallet_type,source_type,source_id,order_id,allocation_id,original_ledger_id,"
                + "original_amount_cents,suggested_amount_cents,recovered_amount_cents,recovery_status,reason,create_by,create_time) "
                + "VALUES(?,?,?,?,?,?,?,?,?,?,0,'pending',?,?,NOW())",
            eventKey, number(ledger.get("beneficiary_user_id")), wallet, ledger.get("source_type"),
            ledger.get("source_id"), orderId,
            allocationId, ledgerId, original, suggestion,
            reason, "commission-recovery-event");
        return 1;
    }

    /** 财务确认或豁免债务；确认后立即用当前同钱包的已结算净收益扣抵。 */
    @Transactional(rollbackFor = Exception.class)
    public void confirm(Long id, Long amountCents, String reason) {
        accessPolicy.assertFinanceAccess();
        if (id == null || amountCents == null || amountCents < 0 || reason == null
            || reason.isBlank() || reason.length() > 500) {
            throw new ServiceException("请填写有效追偿金额和处理原因");
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
            "SELECT * FROM dist_commission_recovery WHERE id=? FOR UPDATE", id);
        if (rows.size() != 1) throw new ServiceException("佣金追偿记录不存在");
        Map<String, Object> row = rows.get(0);
        if (!"pending".equals(row.get("recovery_status"))) {
            throw new ServiceException("追偿记录已处理，不能重复确认");
        }
        long suggested = number(row.get("suggested_amount_cents"));
        if (amountCents > suggested) throw new ServiceException("确认追偿金额不能超过建议上限");
        String status = amountCents == 0 ? "waived" : "confirmed";
        jdbc.update("UPDATE dist_commission_recovery SET confirmed_amount_cents=?,recovery_status=?,confirmed_reason=?,"
                + "confirmed_by=?,confirmed_time=NOW(),update_by=?,update_time=NOW() "
                + "WHERE id=? AND recovery_status='pending'",
            amountCents, status, reason.trim(), SecurityUtils.getUsername(), SecurityUtils.getUsername(), id);
        if (amountCents > 0) collect(number(row.get("beneficiary_user_id")), String.valueOf(row.get("wallet_type")));
    }

    /** 收益结算付款后调用，将已确认债务从尚未提现的同钱包正向台账中逐笔扣抵。 */
    @Transactional(rollbackFor = Exception.class)
    public void collect(Long userId, String walletType) {
        if (userId == null || userId <= 0 || !Set.of(WALLET_HIERARCHY, WALLET_DIRECT_REFERRAL).contains(walletType)) return;
        List<Map<String, Object>> debts = jdbc.queryForList(
            "SELECT * FROM dist_commission_recovery WHERE beneficiary_user_id=? AND wallet_type=? "
                + "AND recovery_status='confirmed' ORDER BY id FOR UPDATE", userId, walletType);
        for (Map<String, Object> debt : debts) collectDebt(debt);
    }

    private void collectDebt(Map<String, Object> debt) {
        long recoveryId = number(debt.get("id"));
        long remaining = number(debt.get("confirmed_amount_cents")) - number(debt.get("recovered_amount_cents"));
        if (remaining <= 0) return;
        String wallet = String.valueOf(debt.get("wallet_type"));
        List<Map<String, Object>> funds = jdbc.queryForList(
            "SELECT * FROM dist_finance_ledger WHERE beneficiary_user_id=? AND ledger_type='commission' "
                + "AND ledger_status='settled' AND withdrawal_id IS NULL AND amount_cents>0 "
                + (WALLET_DIRECT_REFERRAL.equals(wallet) ? "AND source_type='referral_income' "
                    : "AND source_type<>'referral_income' AND source_type<>'commission_recovery' ")
                + "ORDER BY id FOR UPDATE", number(debt.get("beneficiary_user_id")));
        Map<Long, Long> chargeByLedger = recoveryChargesForFunds(funds);
        Map<Long, Long> positiveByGroup = new HashMap<>();
        Map<Long, Long> chargedByGroup = new HashMap<>();
        Map<Long, Long> settlementByLedger = new HashMap<>();
        for (Map<String, Object> fund : funds) {
            long fundId = number(fund.get("id"));
            Long settlementId = nullableNumber(fund.get("settlement_id"));
            long groupId = settlementId == null ? -fundId : settlementId;
            settlementByLedger.put(fundId, groupId);
            positiveByGroup.merge(groupId, number(fund.get("amount_cents")), Long::sum);
            chargedByGroup.merge(groupId, chargeByLedger.getOrDefault(fundId, 0L), Long::sum);
        }
        Set<Long> settlementIds = funds.stream().map(fund -> nullableNumber(fund.get("settlement_id")))
            .filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.toSet());
        if (!settlementIds.isEmpty()) {
            String placeholders = String.join(",", Collections.nCopies(settlementIds.size(), "?"));
            List<Object> args = new ArrayList<>(settlementIds);
            args.add(number(debt.get("beneficiary_user_id")));
            List<Map<String, Object>> taxes = jdbc.queryForList("SELECT settlement_id,SUM(amount_cents) amount_cents "
                    + "FROM dist_finance_ledger WHERE settlement_id IN (" + placeholders + ") "
                    + "AND beneficiary_user_id=? AND source_type='settlement_tax' AND ledger_status='settled' "
                    + "AND withdrawal_id IS NULL GROUP BY settlement_id", args.toArray());
            for (Map<String, Object> tax : taxes) {
                long groupId = number(tax.get("settlement_id"));
                positiveByGroup.merge(groupId, number(tax.get("amount_cents")), Long::sum);
            }
        }
        Map<Long, Long> netByGroup = new HashMap<>();
        positiveByGroup.forEach((groupId, gross) -> netByGroup.put(groupId,
            Math.max(0L, gross - chargedByGroup.getOrDefault(groupId, 0L))));
        for (Map<String, Object> fund : funds) {
            if (remaining <= 0) break;
            long fundId = number(fund.get("id"));
            if (jdbc.queryForObject("SELECT COUNT(*) FROM dist_commission_recovery_charge "
                    + "WHERE recovery_id=? AND source_ledger_id=?", Long.class, recoveryId, fundId) > 0) continue;
            long alreadyCharged = chargeByLedger.getOrDefault(fundId, 0L);
            long available = Math.max(0L, number(fund.get("amount_cents")) - alreadyCharged);
            long groupAvailable = netByGroup.getOrDefault(settlementByLedger.get(fundId), 0L);
            long charge = Math.min(remaining, Math.min(available, groupAvailable));
            if (charge <= 0) continue;
            DistFinanceLedger offset = new DistFinanceLedger();
            offset.setLedgerNo("FR" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
            offset.setIdempotencyKey("commission_recovery:" + recoveryId + ":" + fundId);
            offset.setLedgerType("commission");
            offset.setBusinessType(wallet);
            offset.setSourceType("commission_recovery");
            offset.setSourceId(recoveryId);
            offset.setSourceNo(String.valueOf(debt.get("event_key")));
            offset.setBeneficiaryUserId(number(debt.get("beneficiary_user_id")));
            offset.setBeneficiaryName((String) fund.get("beneficiary_name"));
            offset.setStoreId(fund.get("store_id") == null ? null : number(fund.get("store_id")));
            offset.setAmountCents(-charge);
            offset.setLedgerStatus("settled");
            offset.setOccurredTime(LocalDateTime.now());
            offset.setAvailableTime(LocalDateTime.now());
            offset.setSnapshotJson("{\"recoveryId\":" + recoveryId + ",\"sourceLedgerId\":" + fundId
                + ",\"walletType\":\"" + wallet + "\"}");
            offset.setRemark("财务确认佣金追偿，抵扣后续已结算收益");
            offset.setCreateBy("commission-recovery");
            ledgerMapper.insert(offset);
            jdbc.update("INSERT INTO dist_commission_recovery_charge "
                    + "(recovery_id,source_ledger_id,amount_cents,offset_ledger_id,create_time) VALUES(?,?,?,?,NOW())",
                recoveryId, fundId, charge, offset.getId());
            jdbc.update("UPDATE dist_commission_recovery SET "
                    + "recovery_status=IF(recovered_amount_cents+?>=confirmed_amount_cents,'recovered','confirmed'), "
                    + "recovered_amount_cents=recovered_amount_cents+?, "
                    + "update_by='commission-recovery',update_time=NOW() WHERE id=?",
                charge, charge, recoveryId);
            remaining -= charge;
            netByGroup.put(settlementByLedger.get(fundId), groupAvailable - charge);
        }
    }

    private Map<Long, Long> recoveryChargesForFunds(List<Map<String, Object>> funds) {
        if (funds.isEmpty()) return Map.of();
        List<Long> ids = funds.stream().map(fund -> number(fund.get("id"))).toList();
        String placeholders = String.join(",", Collections.nCopies(ids.size(), "?"));
        Map<Long, Long> result = new HashMap<>();
        jdbc.queryForList("SELECT source_ledger_id,SUM(amount_cents) amount_cents "
                + "FROM dist_commission_recovery_charge WHERE source_ledger_id IN (" + placeholders + ") "
                + "GROUP BY source_ledger_id", ids.toArray())
            .forEach(row -> result.put(number(row.get("source_ledger_id")), number(row.get("amount_cents"))));
        return result;
    }

    /** 提现必须带上此前自动生成的负向追偿台账，确保请求金额按同钱包净额核算。 */
    @Transactional(readOnly = true)
    public List<DistFinanceLedger> withdrawalOffsets(Long userId, String walletType, List<Long> sourceLedgerIds) {
        if (userId == null || walletType == null || sourceLedgerIds == null || sourceLedgerIds.isEmpty()) return List.of();
        String placeholders = String.join(",", Collections.nCopies(sourceLedgerIds.size(), "?"));
        List<Object> args = new ArrayList<>();
        args.add(userId);
        args.add(walletType);
        args.addAll(sourceLedgerIds);
        List<Long> offsetIds = jdbc.queryForList("SELECT o.id FROM dist_commission_recovery_charge c "
                + "JOIN dist_commission_recovery r ON r.id=c.recovery_id "
                + "JOIN dist_finance_ledger o ON o.id=c.offset_ledger_id "
                + "WHERE r.beneficiary_user_id=? AND r.wallet_type=? AND c.source_ledger_id IN (" + placeholders + ") "
                + "AND o.ledger_status='settled' AND o.withdrawal_id IS NULL ORDER BY o.id",
            Long.class, args.toArray());
        return offsetIds.isEmpty() ? List.of() : ledgerMapper.selectBatchIds(offsetIds);
    }

    @Transactional(readOnly = true)
    public Map<Long, Long> offsetsBySourceLedgers(Long userId, String walletType, List<Long> sourceLedgerIds) {
        if (userId == null || walletType == null || sourceLedgerIds == null || sourceLedgerIds.isEmpty()) return Map.of();
        String placeholders = String.join(",", Collections.nCopies(sourceLedgerIds.size(), "?"));
        List<Object> args = new ArrayList<>();
        args.add(userId);
        args.add(walletType);
        args.addAll(sourceLedgerIds);
        Map<Long, Long> result = new java.util.HashMap<>();
        jdbc.queryForList("SELECT c.source_ledger_id,SUM(c.amount_cents) amount_cents "
                + "FROM dist_commission_recovery_charge c JOIN dist_commission_recovery r ON r.id=c.recovery_id "
                + "JOIN dist_finance_ledger o ON o.id=c.offset_ledger_id AND o.ledger_status<>'reversed' "
                + "WHERE r.beneficiary_user_id=? AND r.wallet_type=? AND c.source_ledger_id IN (" + placeholders + ") "
                + "GROUP BY c.source_ledger_id", args.toArray())
            .forEach(row -> result.put(number(row.get("source_ledger_id")), number(row.get("amount_cents"))));
        return result;
    }

    @Transactional(readOnly = true)
    public void assertNoPendingRecovery(Long userId, String walletType) {
        if (userId == null || walletType == null) return;
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM dist_commission_recovery "
            + "WHERE beneficiary_user_id=? AND wallet_type=? AND recovery_status='pending'",
            Long.class, userId, walletType);
        if (count != null && count > 0) throw new ServiceException("该佣金钱包有待审核追偿，暂不能提现");
    }

    @Transactional(readOnly = true)
    public void assertNoOutstandingRecovery(Long userId, String walletType) {
        if (userId == null || walletType == null) return;
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM dist_commission_recovery "
            + "WHERE beneficiary_user_id=? AND wallet_type=? AND recovery_status='confirmed' "
            + "AND confirmed_amount_cents>recovered_amount_cents", Long.class, userId, walletType);
        if (count != null && count > 0) throw new ServiceException("该佣金钱包仍有未扣抵追偿，暂不能提现");
    }

    /** 台账列表按当前页批量解析追偿来源，避免逐行查询追偿、订单和原台账。 */
    @Transactional(readOnly = true)
    public Map<Long, Map<String, Object>> sourceContexts(List<Long> recoveryIds) {
        accessPolicy.assertFinanceAccess();
        List<Long> ids = recoveryIds == null ? List.of() : recoveryIds.stream()
            .filter(java.util.Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) return Map.of();
        String placeholders = String.join(",", Collections.nCopies(ids.size(), "?"));
        String sql = "SELECT r.id recovery_id,r.source_type,r.source_id,r.order_id,r.allocation_id,r.original_ledger_id,"
            + "r.event_key,r.reason,r.confirmed_reason,r.recovery_status,l.ledger_no original_ledger_no,"
            + "o.order_no,i.income_type referral_income_type,i.business_no referral_business_no,"
            + "rr.business_no referral_record_business_no,rr.referral_type,rr.order_no referral_order_no,"
            + "COALESCE(s.store_name,rr.store_name) store_name,p.policy_no,a.order_no allocation_order_no "
            + "FROM dist_commission_recovery r LEFT JOIN dist_finance_ledger l ON l.id=r.original_ledger_id "
            + "LEFT JOIN car_order o ON o.id=r.order_id "
            + "LEFT JOIN dist_referral_income_detail i ON r.source_type='referral_income' AND i.id=r.source_id "
            + "LEFT JOIN dist_referral_record rr ON rr.id=i.referral_record_id "
            + "LEFT JOIN dist_store s ON s.id=COALESCE(rr.referee_store_id,i.store_id) "
            + "LEFT JOIN car_insurance_policy p ON r.source_type='insurance_policy_commission' AND p.id=r.source_id "
            + "LEFT JOIN dist_income_allocation a ON r.source_type IN ('income_allocation','income_allocation_recovery') AND a.id=r.source_id "
            + "WHERE r.id IN (" + placeholders + ")";
        List<Map<String, Object>> rows = jdbc.queryForList(sql, ids.toArray());
        Map<Long, Map<String, Object>> result = new HashMap<>();
        for (Map<String, Object> row : rows) result.put(number(row.get("recovery_id")), row);
        return result;
    }
    @Transactional(readOnly = true)
    public Map<String, Object> list(int pageNum, int pageSize, String status, String walletType) {
        accessPolicy.assertFinanceAccess();
        int size = Math.max(1, Math.min(pageSize, 100));
        int page = Math.max(1, pageNum);
        String where = " WHERE (? IS NULL OR recovery_status=?) AND (? IS NULL OR wallet_type=?) ";
        List<Map<String, Object>> records = jdbc.queryForList("SELECT * FROM dist_commission_recovery" + where
                + " ORDER BY id DESC LIMIT ? OFFSET ?", blankToNull(status), blankToNull(status),
            blankToNull(walletType), blankToNull(walletType), size, (page - 1) * size);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM dist_commission_recovery" + where,
            Long.class, blankToNull(status), blankToNull(status), blankToNull(walletType), blankToNull(walletType));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("records", records);
        result.put("total", total == null ? 0L : total);
        result.put("pageNum", page);
        result.put("pageSize", size);
        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(Long id) {
        accessPolicy.assertFinanceAccess();
        List<Map<String, Object>> rows = jdbc.queryForList(
            "SELECT r.*,l.ledger_no,l.source_no,l.amount_cents original_ledger_amount,l.ledger_status original_ledger_status "
                + "FROM dist_commission_recovery r LEFT JOIN dist_finance_ledger l ON l.id=r.original_ledger_id WHERE r.id=?", id);
        if (rows.size() != 1) throw new ServiceException("佣金追偿记录不存在");
        Map<String, Object> result = new LinkedHashMap<>(rows.get(0));
        result.put("charges", jdbc.queryForList(
            "SELECT c.*,s.ledger_no source_ledger_no,o.ledger_no offset_ledger_no FROM dist_commission_recovery_charge c "
                + "JOIN dist_finance_ledger s ON s.id=c.source_ledger_id JOIN dist_finance_ledger o ON o.id=c.offset_ledger_id "
                + "WHERE c.recovery_id=? ORDER BY c.id", id));
        return result;
    }

    public String walletType(String sourceType) {
        return "referral_income".equals(sourceType) ? WALLET_DIRECT_REFERRAL : WALLET_HIERARCHY;
    }

    private boolean isRegionalCommission(Object snapshotJson) {
        if (snapshotJson == null) return false;
        String json = String.valueOf(snapshotJson);
        return json.contains("\"levelKey\":\"province\"") || json.contains("\"levelKey\":\"city\"")
            || json.contains("\"levelKey\":\"district\"");
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private long number(Object value) {
        return value == null ? 0L : ((Number) value).longValue();
    }

    private Long nullableNumber(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }
}
