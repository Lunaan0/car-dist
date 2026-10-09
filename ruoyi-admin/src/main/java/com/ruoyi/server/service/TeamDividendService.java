package com.ruoyi.server.service;

import com.ruoyi.server.support.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.domain.*;
import com.ruoyi.server.entity.dto.TeamDividendRequest;
import com.ruoyi.server.mapper.*;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.uuid.IdUtils;
import com.ruoyi.server.utils.AppDateRangeUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/** 灵活批次只改变团队收益发放；可提现资金仍由原财务台账和提现分配表维护。 */
@Service
@RequiredArgsConstructor
public class TeamDividendService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final FinanceSensitiveAccessPolicy access;
    private final FinanceComplianceService compliance;
    private final DistIncomeAllocationMapper allocations;
    private final DistDividendBatchMapper batches;
    private final DistDividendBatchItemMapper items;
    private final DistFinanceLedgerMapper ledgers;
    private final TeamDividendRecoveryService recovery;
    @org.springframework.beans.factory.annotation.Autowired private MoneySourceEnvironmentService moneySourceEnvironment;
    /** 所有团队分红查询统一使用收益表别名，便于名称筛选复用到列表、统计和预览。 */
    private static final String TEAM = " a.settlement_mode='monthly' AND a.visibility_scope='finance_only' AND a.benefit_type='region_dividend' ";
    private static final Map<String, String> TABLES = Map.of(
        "car_order_commission", "car_order", "accessory_order_commission", "dist_accessory_order",
        "charging_order_commission", "dist_charging_order", "maintenance_order_commission", "dist_maintenance_order",
        "rescue_order_commission", "dist_rescue_order", "insurance_policy_commission", "car_insurance_policy");

    public Map<String, Object> list(TeamDividendRequest request) {
        request = requireRequest(request);
        access.assertFinanceAccess();
        Filter f = filter(request);
        int page = page(request.getPageNum()), size = size(request.getPageSize());
        List<Object> args = new ArrayList<>(f.args());
        args.add(size); args.add((page - 1) * size);
        List<Map<String, Object>> records = query("SELECT a.*, s.store_name AS store_name FROM dist_income_allocation a "
            + "LEFT JOIN dist_store s ON s.id=a.store_id WHERE " + f.sql()
            + " ORDER BY a.eligible_time DESC,a.id DESC LIMIT ? OFFSET ?", args.toArray());
        for (Map<String, Object> record : records) {
            DistIncomeAllocation a = allocations.selectById(number(record.get("id")));
            FinanceComplianceService.SourceFacts facts = compliance.allocationSourceFacts(a);
            record.put("orderAmountCents", facts.orderAmountCents());
            record.put("sourceEligible", facts.eligible() && a.getStoreId() != null);
        }
        return Map.of("records", records, "total", jdbc.queryForObject(
            "SELECT COUNT(*) FROM dist_income_allocation a WHERE " + f.sql(), Long.class, f.args().toArray()));
    }

    public Map<String, Object> statistics(TeamDividendRequest request) {
        request = requireRequest(request);
        access.assertFinanceAccess();
        return summarize(request);
    }

    /** 兼容未带日期的旧调用方，默认汇总本人全部团队收益。 */
    public Map<String, Object> mySummary(Long userId) {
        return mySummary(userId, null, null);
    }

    /** APP 的唯一新输出是聚合对象，按收益生效时间筛选经营和奖励统计。 */
    public Map<String, Object> mySummary(Long userId, LocalDate beginDate, LocalDate endDate) {
        AppDateRangeUtils.validate(beginDate, endDate);
        compliance.listMyMonthlyDividends(userId, 1, 1); // 复用现有代理身份校验。
        TeamDividendRequest request = new TeamDividendRequest();
        request.setBeneficiaryUserId(userId);
        request.setBeginTime(AppDateRangeUtils.beginTime(beginDate));
        request.setEndTime(AppDateRangeUtils.endTimeExclusive(endDate));
        return summarize(request);
    }

    private Map<String, Object> summarize(TeamDividendRequest request) {
        Filter f = filter(request);
        List<Map<String, Object>> rows = query("SELECT a.* FROM dist_income_allocation a WHERE " + f.sql(), f.args().toArray());
        Map<String, Long> counts = new LinkedHashMap<>();
        TABLES.keySet().stream().sorted().forEach(key -> counts.put(key, 0L));
        Set<String> orders = new HashSet<>();
        Set<String> pendingOrders = new HashSet<>();
        Set<String> settledOrders = new HashSet<>();
        Set<Long> settledItems = new HashSet<>();
        long reference = 0, pending = 0, performance = 0;
        for (Map<String, Object> row : rows) {
            if ("reversed".equals(row.get("allocationStatus"))) continue;
            DistIncomeAllocation a = allocations.selectById(number(row.get("id")));
            var facts = compliance.allocationSourceFacts(a);
            if (!facts.eligible() && !"settled".equals(a.getAllocationStatus())) continue;
            String source = source(a);
            String orderKey = source + ":" + a.getOrderId();
            if (orders.add(source + ":" + a.getOrderId())) {
                counts.merge(source, 1L, Long::sum);
                performance = Math.addExact(performance, facts.orderAmountCents());
            }
            reference = Math.addExact(reference, value(a.getAdjustedAmountCents()));
            if (!"settled".equals(a.getAllocationStatus())) {
                pending = Math.addExact(pending, value(a.getAdjustedAmountCents()));
                pendingOrders.add(orderKey);
            } else {
                settledOrders.add(orderKey);
                if (a.getBatchItemId() != null) settledItems.add(a.getBatchItemId());
            }
        }
        long settled = 0, settledGross = 0, settledTax = 0;
        for (Long id : settledItems) {
            List<Map<String, Object>> paid = jdbc.queryForList("SELECT gross_amount_cents,final_tax_cents,net_amount_cents "
                + "FROM dist_dividend_batch_item WHERE id=? AND item_status='paid'", id);
            if (paid.isEmpty()) continue;
            Map<String, Object> item = paid.get(0);
            settledGross = Math.addExact(settledGross, number(item.get("gross_amount_cents")));
            settledTax = Math.addExact(settledTax, number(item.get("final_tax_cents")));
            settled = Math.addExact(settled, number(item.get("net_amount_cents")));
        }
        return Map.of("orderCounts", counts, "orderCount", orders.size(), "orderAmountCents", performance,
            "referenceAmountCents", reference, "pendingAmountCents", pending, "settledAmountCents", settled,
            "settledGrossAmountCents", settledGross, "settledTaxAmountCents", settledTax,
            "pendingOrderCount", pendingOrders.size(), "settledOrderCount", settledOrders.size());
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> preview(TeamDividendRequest request) {
        request = requireRequest(request);
        access.assertFinanceAccess();
        Filter f = filter(request);
        List<Map<String, Object>> candidates = query("SELECT a.id FROM dist_income_allocation a WHERE " + f.sql()
            + " AND a.allocation_status='eligible' AND a.batch_id IS NULL ORDER BY a.id", f.args().toArray());
        if (candidates.isEmpty()) throw new ServiceException("没有可结算团队收益");
        if (candidates.size() > 10000) throw new ServiceException("单批次最多10000条收益，请缩小筛选范围");
        if (request.getAllocationIds() != null && !request.getAllocationIds().isEmpty()
            && candidates.size() != new HashSet<>(request.getAllocationIds()).size())
            throw new ServiceException("部分所选收益已失效或已被占用，请刷新");
        if (request.getAllocationIds() != null && request.getAllocationIds().stream().anyMatch(id -> id == null || id <= 0)) {
            throw new ServiceException("选单范围不合法");
        }
        List<Map<String, Object>> frozen = new ArrayList<>();
        for (Map<String, Object> row : candidates) frozen.add(freeze(allocations.selectById(number(row.get("id"))), false));
        String token = IdUtils.fastSimpleUUID();
        jdbc.update("INSERT INTO dist_team_dividend_preview(token,operator_name,selection_json,filter_json,expires_at) VALUES(?,?,?,?,?)",
            token, operator(), encode(frozen), encode(request), LocalDateTime.now().plusMinutes(30));
        return Map.of("previewToken", token, "allocationCount", frozen.size(), "items", group(frozen));
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(TeamDividendRequest request) {
        request = requireRequest(request);
        access.assertFinanceAccess();
        requireText(request.getRequestId(), "缺少请求幂等键");
        String requestId = request.getRequestId().trim();
        if (requestId.length() > 100) throw new ServiceException("请求幂等键过长");
        request.setRequestId(requestId);
        List<Map<String, Object>> prior = query("SELECT id,create_by FROM dist_dividend_batch WHERE request_id=?", requestId);
        if (!prior.isEmpty()) {
            if (!operator().equals(String.valueOf(prior.get(0).get("createBy")))) {
                throw new ServiceException("幂等请求已被其他财务使用");
            }
            return number(prior.get(0).get("id"));
        }
        Map<String, Object> preview = one("SELECT * FROM dist_team_dividend_preview WHERE token=? FOR UPDATE", request.getPreviewToken());
        if (!operator().equals(preview.get("operatorName"))) throw new ServiceException("不能使用其他财务的选单预览");
        if (preview.get("batchId") != null) return number(preview.get("batchId"));
        // DATETIME 字段在不同 JDBC 驱动/配置下可能返回 LocalDateTime 或 Timestamp；统一转换后再做过期判断，避免类型强转导致创建草稿失败。
        LocalDateTime expiry = localDateTime(preview.get("expiresAt"));
        if (expiry.isBefore(LocalDateTime.now())) throw new ServiceException("选单预览已过期，请重新预览");
        List<Map<String, Object>> frozen = decodeRows(String.valueOf(preview.get("selectionJson")));
        for (Map<String, Object> row : frozen) {
            DistIncomeAllocation current = lockAllocation(number(row.get("id")));
            if (!"eligible".equals(current.getAllocationStatus()) || current.getBatchId() != null
                || !encode(row).equals(encode(freeze(current, true)))) throw new ServiceException("收益或订单已变化，请重新预览");
        }
        DistDividendBatch batch = new DistDividendBatch();
        batch.setBatchNo("TD" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
        batch.setPeriodMonth(LocalDate.now().withDayOfMonth(1));
        batch.setBatchStatus("draft"); batch.setAllocationCount(frozen.size());
        List<Map<String, Object>> groups = group(frozen);
        batch.setBeneficiaryCount(groups.size());
        long reference = frozen.stream().mapToLong(row -> number(row.get("referenceAmountCents"))).sum();
        batch.setGrossAmountCents(reference); batch.setNetAmountCents(reference); batch.setTaxAmountCents(0L);
        batch.setCreateBy(operator()); batches.insert(batch);
        // 批次必须保存实际冻结的收益集合；筛选条件只能用于追溯，不能替代选单快照。
        // 后续核税、入账和审计均以 selection_json 对应的冻结明细为准。
        jdbc.update("UPDATE dist_dividend_batch SET batch_mode='flexible',request_id=?,selection_json=?,reference_amount_cents=? WHERE id=?",
            request.getRequestId(), preview.get("selectionJson"), reference, batch.getId());
        for (Map<String, Object> g : groups) {
            DistDividendBatchItem item = new DistDividendBatchItem();
            item.setBatchId(batch.getId()); item.setBeneficiaryUserId(number(g.get("beneficiaryUserId")));
            item.setBeneficiaryName(String.valueOf(g.get("beneficiaryName"))); item.setRoleLevel(String.valueOf(g.get("roleLevel")));
            item.setAllocationCount(((Number) g.get("allocationCount")).intValue());
            item.setGrossAmountCents(number(g.get("referenceAmountCents"))); item.setNetAmountCents(item.getGrossAmountCents());
            item.setComputedTaxCents(0L); item.setTaxAdjustmentCents(0L); item.setFinalTaxCents(0L);
            item.setItemStatus("draft"); item.setCreateBy(operator()); items.insert(item);
            jdbc.update("UPDATE dist_dividend_batch_item SET reference_amount_cents=?,actual_amount_cents=? WHERE id=?",
                item.getGrossAmountCents(), item.getGrossAmountCents(), item.getId());
            for (Map<String, Object> row : frozen) {
                if (!key(row).equals(key(g))) continue;
                int changed = jdbc.update("UPDATE dist_income_allocation SET allocation_status='batched',batch_id=?,batch_item_id=?"
                    + " WHERE id=? AND allocation_status='eligible' AND batch_id IS NULL", batch.getId(), item.getId(), row.get("id"));
                if (changed != 1) throw new ServiceException("收益已被其他批次占用");
                jdbc.update("INSERT INTO dist_team_dividend_order(batch_id,item_id,allocation_id,active_allocation_id,source_type,order_id,order_no,"
                    + "beneficiary_user_id,role_level,store_id,reference_amount_cents,order_amount_cents,snapshot_json) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    batch.getId(), item.getId(), row.get("id"), row.get("id"), row.get("sourceType"), row.get("orderId"), row.get("orderNo"),
                    row.get("beneficiaryUserId"), row.get("roleLevel"), row.get("storeId"), row.get("referenceAmountCents"), row.get("orderAmountCents"), encode(row));
            }
        }
        jdbc.update("UPDATE dist_team_dividend_preview SET batch_id=? WHERE token=?", batch.getId(), request.getPreviewToken());
        refreshTaxes(batch.getId(), batch.getPeriodMonth());
        audit(batch.getId(), "创建草稿", null, frozen, "按冻结的选单预览创建批次");
        return batch.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void adjust(Long id, TeamDividendRequest request) {
        request = requireRequest(request);
        access.assertFinanceAccess();
        Map<String, Object> batch = draft(id, request.getVersion());
        requireText(request.getReason(), "请填写金额调整原因");
        List<Map<String, Object>> before = query("SELECT * FROM dist_dividend_batch_item WHERE batch_id=? ORDER BY id", id);
        if (request.getAmounts() == null || request.getAmounts().size() != before.size()) throw new ServiceException("请提交全部代理金额");
        Set<Long> seen = new HashSet<>();
        for (TeamDividendRequest.Amount amount : request.getAmounts()) {
            if (amount.getItemId() == null || !seen.add(amount.getItemId())) throw new ServiceException("代理汇总项重复");
            Map<String, Object> old = before.stream().filter(row -> number(row.get("id")) == amount.getItemId()).findFirst()
                .orElseThrow(() -> new ServiceException("汇总项不属于当前批次"));
            validateAmount(amount.getActualAmountCents());
            Long adjustment = amount.getTaxAdjustmentCents();
            // 旧客户端把 taxAmountCents 当作最终税额提交；仅在具备核税权限时接受并转换为相对自动税额的修正。
            if (adjustment == null && amount.getTaxAmountCents() != null) {
                adjustment = Math.subtractExact(amount.getTaxAmountCents(), number(old.get("computedTaxCents")));
            }
            if (adjustment == null) adjustment = 0L;
            if (adjustment != 0L) {
                access.assertTaxAdjustmentAccess();
                if (request.getReason() == null || request.getReason().isBlank()) throw new ServiceException("人工调整税额必须填写原因");
            }
            if (adjustment < -1_000_000_000_000L || adjustment > 1_000_000_000_000L) throw new ServiceException("税额修正超出范围");
            jdbc.update("UPDATE dist_dividend_batch_item SET actual_amount_cents=?,tax_adjustment_cents=? WHERE id=?",
                amount.getActualAmountCents(), adjustment, amount.getItemId());
        }
        refreshTaxes(id, localDate(batch.get("periodMonth")));
        audit(id, "保存金额", before, request.getAmounts(), request.getReason());
    }

    @Transactional(rollbackFor = Exception.class)
    public void settle(Long id, TeamDividendRequest request) {
        request = requireRequest(request);
        access.assertFinanceAccess();
        Map<String, Object> batch = one("SELECT * FROM dist_dividend_batch WHERE id=? FOR UPDATE", id);
        if ("paid".equals(batch.get("batchStatus")) && "flexible".equals(batch.get("batchMode"))) return;
        checkDraft(batch, request.getVersion());
        // 灵活批次也必须执行职责分离，不能由制单人直接确认资金入账。
        if (operator().equals(String.valueOf(batch.get("createBy")))) {
            throw new ServiceException("分红批次必须由非制单人复核下发");
        }
        refreshTaxes(id, localDate(batch.get("periodMonth")));
        List<Map<String, Object>> links = query("SELECT * FROM dist_team_dividend_order WHERE batch_id=? ORDER BY allocation_id", id);
        if (links.isEmpty()) throw new ServiceException("批次没有有效订单");
        for (Map<String, Object> link : links) {
            DistIncomeAllocation a = lockAllocation(number(link.get("allocationId")));
            if (!"batched".equals(a.getAllocationStatus()) || !id.equals(a.getBatchId())
                || !String.valueOf(link.get("snapshotJson")).equals(encode(freeze(a, true))))
                throw new ServiceException("订单或收益已变化，请取消草稿并重新选单确认");
        }
        List<Map<String, Object>> payItems = query("SELECT * FROM dist_dividend_batch_item WHERE batch_id=? ORDER BY beneficiary_user_id,id", id);
        for (Map<String, Object> item : payItems) {
            long beneficiary = number(item.get("beneficiaryUserId"));
            jdbc.queryForList("SELECT id FROM dist_user WHERE id=? FOR UPDATE", beneficiary);
            long actual = number(item.get("netAmountCents"));
            // 入账可能在网络超时后被重试；先按永久幂等键读取已有台账，避免重复插入或重复增加可提现余额。
            String idempotencyKey = "team_dividend:" + item.get("id");
            DistFinanceLedger ledger = ledgers.selectOne(new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getIdempotencyKey, idempotencyKey).last("LIMIT 1"));
            if (ledger != null && (!"settled".equals(ledger.getLedgerStatus())
                || number(ledger.getAmountCents()) != actual)) {
                throw new ServiceException("团队分红已有不一致的入账台账，请先完成财务核对");
            }
            if (ledger == null) {
                ledger = new DistFinanceLedger();
                ledger.setLedgerNo("FL" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
                ledger.setIdempotencyKey(idempotencyKey);
                ledger.setLedgerType("monthly_dividend"); ledger.setBusinessType("other");
                ledger.setSourceType("monthly_agent_dividend"); ledger.setSourceId(number(item.get("id")));
                moneySourceEnvironment.stampNew(ledger);
                ledger.setSourceNo(String.valueOf(batch.get("batchNo"))); ledger.setBeneficiaryUserId(beneficiary);
                ledger.setBeneficiaryName(String.valueOf(item.get("beneficiaryName"))); ledger.setAmountCents(actual);
                ledger.setLedgerStatus("settled"); ledger.setOccurredTime(LocalDateTime.now()); ledger.setAvailableTime(LocalDateTime.now());
                ledger.setSnapshotJson(encode(Map.of("batchId", id, "actualNetCents", actual, "taxCents", number(item.get("finalTaxCents")))));
                ledger.setCreateBy(operator());
                try {
                    ledgers.insert(ledger);
                } catch (DuplicateKeyException duplicate) {
                    ledger = ledgers.selectOne(new LambdaQueryWrapper<DistFinanceLedger>()
                        .eq(DistFinanceLedger::getIdempotencyKey, idempotencyKey).last("LIMIT 1"));
                    if (ledger == null) throw duplicate;
                }
            }
            moneySourceEnvironment.refreshUnknown(ledger);
            jdbc.update("UPDATE dist_dividend_batch_item SET item_status='paid',ledger_id=? WHERE id=?", ledger.getId(), item.get("id"));
            jdbc.update("UPDATE dist_income_allocation SET allocation_status='settled',ledger_id=? WHERE batch_item_id=? AND allocation_status='batched'",
                ledger.getId(), item.get("id"));
        }
        jdbc.update("UPDATE dist_dividend_batch SET batch_status='paid',settled_by=?,settled_time=NOW(),version=version+1 WHERE id=?", operator(), id);
        payItems.stream().map(row -> number(row.get("beneficiaryUserId"))).distinct().forEach(recovery::collect);
        audit(id, "确认入账", batch, payItems, "财务确认税后实际分红入账");
    }

    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long id, TeamDividendRequest request) {
        request = requireRequest(request);
        access.assertFinanceAccess(); draft(id, request.getVersion()); requireText(request.getReason(), "请填写取消原因");
        jdbc.update("UPDATE dist_income_allocation SET allocation_status='eligible',batch_id=NULL,batch_item_id=NULL WHERE batch_id=? AND allocation_status='batched'", id);
        jdbc.update("UPDATE dist_team_dividend_order SET active_allocation_id=NULL WHERE batch_id=?", id);
        jdbc.update("UPDATE dist_dividend_batch_item SET item_status='cancelled' WHERE batch_id=?", id);
        jdbc.update("UPDATE dist_dividend_batch SET batch_status='cancelled',version=version+1 WHERE id=?", id);
        audit(id, "取消草稿", null, null, request.getReason());
    }

    public Map<String, Object> history(TeamDividendRequest request) {
        request = requireRequest(request);
        access.assertFinanceAccess();
        int size = size(request.getPageSize());
        return Map.of("records", query("SELECT * FROM dist_dividend_batch ORDER BY id DESC LIMIT ? OFFSET ?", size, (page(request.getPageNum())-1)*size),
            "total", jdbc.queryForObject("SELECT COUNT(*) FROM dist_dividend_batch", Long.class));
    }

    public Map<String, Object> detail(Long id) {
        access.assertFinanceAccess();
        Map<String, Object> batch = one("SELECT * FROM dist_dividend_batch WHERE id=?", id);
        batch.put("items", query("SELECT * FROM dist_dividend_batch_item WHERE batch_id=? ORDER BY id", id));
        batch.put("audit", query("SELECT * FROM dist_team_dividend_audit WHERE batch_id=? ORDER BY id", id));
        return batch;
    }

    public Map<String, Object> orders(Long id, TeamDividendRequest request) {
        request = requireRequest(request);
        access.assertFinanceAccess(); int size = size(request.getPageSize());
        return Map.of("records", query("SELECT o.*, s.store_name AS store_name FROM dist_team_dividend_order o "
                + "LEFT JOIN dist_store s ON s.id=o.store_id WHERE o.batch_id=? ORDER BY o.id LIMIT ? OFFSET ?", id, size, (page(request.getPageNum())-1)*size),
            "total", jdbc.queryForObject("SELECT COUNT(*) FROM dist_team_dividend_order WHERE batch_id=?", Long.class, id));
    }

    private Map<String, Object> freeze(DistIncomeAllocation a, boolean lockSource) {
        if (a == null || a.getStoreId() == null || !"region_dividend".equals(a.getBenefitType())) throw new ServiceException("收益缺少有效门店或团队归属");
        String source = source(a);
        String table = TABLES.get(source);
        if (table == null) throw new ServiceException("不支持的订单来源");
        if (lockSource) jdbc.queryForList("SELECT id FROM " + table + " WHERE id=? FOR UPDATE", a.getOrderId());
        var facts = compliance.allocationSourceFacts(a);
        if (!facts.eligible()) throw new ServiceException("订单尚未生效、已取消或已退款：" + a.getOrderNo());
        // 旧逐单台账一旦存在，不能在新收益池中再次发放，交由迁移核对处理。
        Long old = jdbc.queryForObject("SELECT COUNT(*) FROM dist_finance_ledger WHERE source_type=? AND source_id=? AND beneficiary_user_id=? AND ledger_status<>'reversed'",
            Long.class, source, a.getOrderId(), a.getBeneficiaryUserId());
        if (old != null && old > 0) throw new ServiceException("订单存在旧逐单台账，请先完成历史核对");
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", a.getId()); row.put("sourceType", source); row.put("orderId", a.getOrderId()); row.put("orderNo", a.getOrderNo());
        row.put("beneficiaryUserId", a.getBeneficiaryUserId()); row.put("beneficiaryName", a.getBeneficiaryName());
        row.put("roleLevel", a.getRoleLevel()); row.put("storeId", a.getStoreId());
        row.put("referenceAmountCents", value(a.getAdjustedAmountCents())); row.put("orderAmountCents", facts.orderAmountCents());
        row.put("ruleVersion", a.getRuleVersion()); row.put("attributionSnapshotJson", a.getAttributionSnapshotJson());
        return row;
    }

    private DistIncomeAllocation lockAllocation(Long id) {
        DistIncomeAllocation a = allocations.selectOne(new LambdaQueryWrapper<DistIncomeAllocation>().eq(DistIncomeAllocation::getId, id).last("FOR UPDATE"));
        if (a == null) throw new ServiceException("收益记录不存在");
        return a;
    }
    private Map<String, Object> draft(Long id, Long version) {
        Map<String, Object> row = one("SELECT * FROM dist_dividend_batch WHERE id=? FOR UPDATE", id); checkDraft(row, version); return row;
    }

    /** 统一重算草稿内全部代理项目，按同一自然月累计免征额计算并同步批次汇总。 */
    private void refreshTaxes(Long batchId, LocalDate taxMonth) {
        List<Map<String, Object>> rows = query("SELECT * FROM dist_dividend_batch_item WHERE batch_id=? ORDER BY beneficiary_user_id,id", batchId);
        List<Long> ids = rows.stream().map(row -> number(row.get("id"))).toList();
        compliance.resetTeamDividendTaxAssessments(ids);
        long gross = 0L, tax = 0L, net = 0L;
        for (Map<String, Object> row : rows) {
            long actualGross = number(row.get("actualAmountCents"));
            Long adjustment = number(row.get("taxAdjustmentCents"));
            FinanceComplianceService.TaxResult result = compliance.calculateTeamDividendTax(
                number(row.get("beneficiaryUserId")), String.valueOf(row.get("roleLevel")), taxMonth,
                number(row.get("id")), actualGross, adjustment,
                row.get("remark") == null ? null : String.valueOf(row.get("remark")));
            jdbc.update("UPDATE dist_dividend_batch_item SET gross_amount_cents=?,computed_tax_cents=?,final_tax_cents=?,net_amount_cents=?,tax_rule_snapshot_json=? WHERE id=?",
                actualGross, result.computedTaxCents(), result.finalTaxCents(), result.netAmountCents(), result.snapshotJson(), row.get("id"));
            gross = Math.addExact(gross, actualGross);
            tax = Math.addExact(tax, result.finalTaxCents());
            net = Math.addExact(net, result.netAmountCents());
        }
        jdbc.update("UPDATE dist_dividend_batch SET gross_amount_cents=?,tax_amount_cents=?,net_amount_cents=?,reference_amount_cents=COALESCE(reference_amount_cents,gross_amount_cents),version=version+1 WHERE id=?",
            gross, tax, net, batchId);
    }
    private void checkDraft(Map<String, Object> batch, Long version) {
        if (!"flexible".equals(batch.get("batchMode")) || !"draft".equals(batch.get("batchStatus"))) throw new ServiceException("仅灵活分红草稿允许此操作");
        if (version == null || number(batch.get("version")) != version) throw new ServiceException("批次已变化，请刷新后重试");
    }
    private List<Map<String, Object>> group(List<Map<String, Object>> rows) {
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> g = result.computeIfAbsent(key(row), ignored -> {
                Map<String, Object> value = new LinkedHashMap<>();
                value.put("beneficiaryUserId", row.get("beneficiaryUserId")); value.put("beneficiaryName", row.get("beneficiaryName"));
                value.put("roleLevel", row.get("roleLevel")); value.put("allocationCount", 0L); value.put("referenceAmountCents", 0L); return value;
            });
            g.put("allocationCount", number(g.get("allocationCount"))+1);
            g.put("referenceAmountCents", Math.addExact(number(g.get("referenceAmountCents")), number(row.get("referenceAmountCents"))));
        }
        return new ArrayList<>(result.values());
    }
    private Filter filter(TeamDividendRequest r) {
        StringBuilder sql = new StringBuilder(TEAM); List<Object> args = new ArrayList<>();
        add(sql,args,"a.beneficiary_user_id",r.getBeneficiaryUserId()); addLike(sql,args,"a.beneficiary_name",r.getBeneficiaryName());
        add(sql,args,"a.role_level",r.getRoleLevel());
        addLikeStore(sql,args,r.getStoreName()); add(sql,args,"a.allocation_status",r.getAllocationStatus());
        if (r.getSourceType()!=null && !r.getSourceType().isBlank()) {
            if (!TABLES.containsKey(r.getSourceType())) throw new ServiceException("订单类型不合法");
            sql.append(" AND COALESCE(a.source_type,'car_order_commission')=?"); args.add(r.getSourceType());
        }
        if (r.getBeginTime()!=null) { sql.append(" AND a.eligible_time>=?"); args.add(r.getBeginTime()); }
        if (r.getEndTime()!=null) { sql.append(" AND a.eligible_time<?"); args.add(r.getEndTime()); }
        if (r.getBeginTime()!=null && r.getEndTime()!=null && !r.getEndTime().isAfter(r.getBeginTime())) throw new ServiceException("结束时间必须晚于开始时间");
        if (r.getAllocationIds()!=null && !r.getAllocationIds().isEmpty()) {
            if (r.getAllocationIds().size()>10000 || r.getAllocationIds().contains(null)) throw new ServiceException("选单范围不合法");
            sql.append(" AND a.id IN (").append(String.join(",",Collections.nCopies(r.getAllocationIds().size(),"?"))).append(")"); args.addAll(r.getAllocationIds());
        }
        return new Filter(sql.toString(),args);
    }
    private void add(StringBuilder sql,List<Object> args,String column,Object value) {
        if (value!=null && !String.valueOf(value).isBlank()) { sql.append(" AND ").append(column).append("=?"); args.add(value); }
    }
    private void addLike(StringBuilder sql,List<Object> args,String column,String value) {
        if (value!=null && !value.isBlank()) {
            sql.append(" AND ").append(column).append(" LIKE CONCAT('%', ?, '%') ESCAPE '!'");
            args.add(escapeLike(value.trim()));
        }
    }
    private void addLikeStore(StringBuilder sql,List<Object> args,String value) {
        if (value!=null && !value.isBlank()) {
            sql.append(" AND EXISTS (SELECT 1 FROM dist_store s_filter WHERE s_filter.id=a.store_id"
                + " AND s_filter.store_name LIKE CONCAT('%', ?, '%') ESCAPE '!')");
            args.add(escapeLike(value.trim()));
        }
    }
    /** 使用 ! 作为 LIKE 转义符，并双写反斜杠，避免特殊字符改变模糊查询语义。 */
    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
    private record Filter(String sql,List<Object> args) { }
    private String source(DistIncomeAllocation a) { return a.getSourceType()==null || a.getSourceType().isBlank() ? "car_order_commission" : a.getSourceType(); }
    private String key(Map<String,Object> row) { return row.get("beneficiaryUserId")+":"+row.get("roleLevel"); }
    private int page(Integer value) { return value==null ? 1 : Math.max(1,Math.min(value,1000000)); }
    private int size(Integer value) { return value==null ? 20 : Math.max(1,Math.min(value,200)); }
    private long value(Long value) { return value==null ? 0L : value; }
    private long number(Object value) { return value==null ? 0L : ((Number)value).longValue(); }
    private LocalDate localDate(Object value) {
        if (value instanceof LocalDate date) return date;
        if (value instanceof java.sql.Date date) return date.toLocalDate();
        if (value instanceof java.util.Date date) return date.toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDate();
        return LocalDate.now().withDayOfMonth(1);
    }
    private LocalDateTime localDateTime(Object value) {
        if (value instanceof LocalDateTime dateTime) return dateTime;
        if (value instanceof java.sql.Timestamp timestamp) return timestamp.toLocalDateTime();
        if (value instanceof java.util.Date date) return date.toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDateTime();
        throw new ServiceException("选单预览过期时间无效，请重新预览");
    }
    private String operator() { return SecurityUtils.getUsername(); }
    private void validateAmount(Long value) { if(value==null || value<0 || value>1_000_000_000_000L) throw new ServiceException("金额须为0至100亿元之间的整数分"); }
    private void requireText(String value,String message) { if(value==null || value.isBlank() || value.length()>500) throw new ServiceException(message); }
    private String encode(Object value) { try { return json.writeValueAsString(value); } catch(Exception e) { throw new ServiceException("分红快照序列化失败"); } }
    private List<Map<String,Object>> decodeRows(String value) { try { return json.readValue(value,new TypeReference<>(){}); } catch(Exception e) { throw new ServiceException("分红快照损坏"); } }
    private TeamDividendRequest requireRequest(TeamDividendRequest request) {
        if (request == null) throw new ServiceException("请求参数不能为空");
        return request;
    }
    private Map<String,Object> one(String sql,Object... args) { List<Map<String,Object>> rows=query(sql,args); if(rows.size()!=1) throw new ServiceException("记录不存在"); return rows.get(0); }
    private List<Map<String,Object>> query(String sql,Object... args) {
        List<Map<String,Object>> result=new ArrayList<>();
        for(Map<String,Object> row:jdbc.queryForList(sql,args)) {
            Map<String,Object> mapped=new LinkedHashMap<>();
            row.forEach((key,value)-> { StringBuilder name=new StringBuilder(); boolean upper=false;
                for(char c:key.toCharArray()) { if(c=='_') upper=true; else { name.append(upper?Character.toUpperCase(c):c); upper=false; } }
                mapped.put(name.toString(),value); }); result.add(mapped);
        } return result;
    }
    private void audit(Long batch,String action,Object before,Object after,String reason) {
        jdbc.update("INSERT INTO dist_team_dividend_audit(batch_id,action,before_json,after_json,reason,operator_name) VALUES(?,?,?,?,?,?)",
            batch,action,encode(before),encode(after),reason,operator());
    }
}
