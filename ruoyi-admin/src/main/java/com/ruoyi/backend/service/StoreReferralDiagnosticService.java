package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.BusinessOutbox;
import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.mapper.BusinessOutboxMapper;
import com.ruoyi.backend.mapper.DistFinanceLedgerMapper;
import com.ruoyi.backend.mapper.DistReferralIncomeDetailMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 后台只读荐店链路诊断：按被推广门店串起推荐事实、收益明细、财务台账和 Outbox 状态。
 * 不提供金额或状态修改入口，避免诊断接口绕过正式财务状态机。
 */
@Service
@RequiredArgsConstructor
public class StoreReferralDiagnosticService {

    private final DistReferralRecordService referralRecordService;
    private final DistReferralIncomeDetailMapper incomeMapper;
    private final DistFinanceLedgerMapper ledgerMapper;
    private final BusinessOutboxMapper outboxMapper;
    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;

    public Map<String, Object> diagnose(Long storeId) {
        List<DistReferralRecord> records = referralRecordService.list(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getRefereeStoreId, storeId)
            .eq(DistReferralRecord::getReferralType, "store")
            .orderByDesc(DistReferralRecord::getId));
        List<Map<String, Object>> chains = records.stream().map(this::diagnoseRecord).toList();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("storeId", storeId);
        result.put("recordCount", chains.size());
        result.put("chains", chains);
        return result;
    }

    /**
     * 诊断表格需要同时展示可读名称和原始编号。名称直接读取当前用户、门店主数据，
     * 不改写收益或台账快照，也不把展示文案固化到接口字段中。
     */
    private String userName(Long userId) {
        if (userId == null) {
            return null;
        }
        DistUser user = distUserService.getById(userId);
        if (user == null) {
            return null;
        }
        return hasText(user.getRealName()) ? user.getRealName() : user.getUsername();
    }

    private String storeName(Long storeId) {
        if (storeId == null) {
            return null;
        }
        DistStore store = distStoreService.getById(storeId);
        return store == null ? null : store.getStoreName();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private Map<String, Object> diagnoseRecord(DistReferralRecord record) {
        List<DistReferralIncomeDetail> incomes = incomeMapper.selectList(new LambdaQueryWrapper<DistReferralIncomeDetail>()
            .eq(DistReferralIncomeDetail::getReferralRecordId, record.getId())
            .orderByDesc(DistReferralIncomeDetail::getId));
        List<Map<String, Object>> incomeRows = incomes.stream().map(income -> {
            List<DistFinanceLedger> ledgers = ledgerMapper.selectList(new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getSourceType, "referral_income")
                .eq(DistFinanceLedger::getSourceId, income.getId())
                .orderByDesc(DistFinanceLedger::getId));
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("incomeDetailId", income.getId());
            row.put("beneficiaryUserId", income.getUserId());
            row.put("beneficiaryName", userName(income.getUserId()));
            row.put("storeId", income.getStoreId());
            row.put("storeName", storeName(income.getStoreId()));
            row.put("businessType", income.getBusinessType());
            row.put("amountCents", income.getAmountCents());
            row.put("incomeStatus", income.getIncomeStatus());
            row.put("financeLedgers", ledgers.stream().map(this::ledgerRow).toList());
            return row;
        }).toList();
        List<BusinessOutbox> events = outboxMapper.selectList(new LambdaQueryWrapper<BusinessOutbox>()
            .and(wrapper -> wrapper.eq(BusinessOutbox::getAggregateId, record.getRefereeStoreId())
                .or().like(BusinessOutbox::getPayloadJson, "\"storeId\":" + record.getRefereeStoreId()))
            .in(BusinessOutbox::getEventType, "CONTRACT_SIGNED", "INCOME_PROJECTION_REFRESH_REQUESTED",
                StoreReferralService.EVENT_STORE_REFERRAL_RECONCILE_REQUESTED)
            .orderByDesc(BusinessOutbox::getId));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("referralRecordId", record.getId());
        result.put("businessNo", record.getBusinessNo());
        result.put("referrerUserId", record.getReferrerId());
        result.put("referrerName", userName(record.getReferrerId()));
        result.put("referrerStoreId", record.getReferrerStoreId());
        result.put("referrerStoreName", storeName(record.getReferrerStoreId()));
        result.put("refereeStoreId", record.getRefereeStoreId());
        result.put("refereeStoreName", storeName(record.getRefereeStoreId()));
        result.put("storeSigned", record.getStoreSigned());
        result.put("storeSignedTime", record.getStoreSignedTime());
        result.put("recordStatus", record.getStatus());
        result.put("settleStatus", record.getSettleStatus());
        result.put("totalBonusCents", record.getTotalBonusCents());
        result.put("incomeDetails", incomeRows);
        result.put("events", events.stream().map(this::eventRow).toList());
        return result;
    }

    private Map<String, Object> ledgerRow(DistFinanceLedger ledger) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("ledgerId", ledger.getId());
        row.put("beneficiaryUserId", ledger.getBeneficiaryUserId());
        row.put("beneficiaryName", userName(ledger.getBeneficiaryUserId()));
        row.put("storeId", ledger.getStoreId());
        row.put("storeName", storeName(ledger.getStoreId()));
        row.put("amountCents", ledger.getAmountCents());
        row.put("ledgerStatus", ledger.getLedgerStatus());
        row.put("sourceType", ledger.getSourceType());
        row.put("sourceId", ledger.getSourceId());
        return row;
    }

    private Map<String, Object> eventRow(BusinessOutbox event) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("eventId", event.getId());
        row.put("eventType", event.getEventType());
        row.put("idempotencyKey", event.getIdempotencyKey());
        row.put("publishStatus", event.getPublishStatus());
        row.put("mqPublishStatus", event.getMqPublishStatus());
        row.put("legacyConsumeStatus", event.getLegacyConsumeStatus());
        row.put("lastError", event.getLastError());
        row.put("mqLastError", event.getMqLastError());
        row.put("legacyLastError", event.getLegacyLastError());
        row.put("createTime", event.getCreateTime());
        return row;
    }
}
