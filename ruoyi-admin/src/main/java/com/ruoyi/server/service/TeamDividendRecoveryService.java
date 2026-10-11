package com.ruoyi.server.service;

import com.ruoyi.server.support.*;

import com.ruoyi.server.entity.domain.DistFinanceLedger;
import com.ruoyi.server.mapper.DistFinanceLedgerMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.uuid.IdUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.*;

/** 退款只登记异常，实际追偿金额由财务确认；扣回只消费未被提现占用的资金。 */
@Service
@RequiredArgsConstructor
public class TeamDividendRecoveryService {
    private final JdbcTemplate jdbc;
    private final DistFinanceLedgerMapper ledgerMapper;
    private final FinanceSensitiveAccessPolicy access;

    @Transactional(rollbackFor=Exception.class)
    public void onRefund(String source, Long orderId, String eventKey) {
        List<Map<String,Object>> rows=jdbc.queryForList("SELECT * FROM dist_income_allocation WHERE COALESCE(source_type,'car_order_commission')=?"
            + " AND order_id=? AND settlement_mode='monthly' AND benefit_type='region_dividend' ORDER BY id FOR UPDATE",source,orderId);
        for(Map<String,Object> row:rows) {
            String status=String.valueOf(row.get("allocation_status"));
            if("settled".equals(status)) {
                jdbc.update("INSERT INTO dist_team_dividend_recovery(event_key,allocation_id,beneficiary_user_id,batch_id,ledger_id,source_type,order_id,reason)"
                    + " VALUES(?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE id=id",eventKey,row.get("id"),row.get("beneficiary_user_id"),
                    row.get("batch_id"),row.get("ledger_id"),source,orderId,"订单退款，待财务确认实际追偿金额");
            } else if(Set.of("pending","eligible","batched").contains(status)) {
                jdbc.update("UPDATE dist_income_allocation SET allocation_status='reversed' WHERE id=?",row.get("id"));
                if(row.get("batch_id")!=null) jdbc.update("UPDATE dist_dividend_batch SET version=version+1 WHERE id=? AND batch_status='draft'",row.get("batch_id"));
            }
        }
    }

    /** 台账列表按当前页批量读取团队分红追偿关联的订单和分红批次。 */
    @Transactional(readOnly=true)
    public Map<Long,Map<String,Object>> sourceContexts(List<Long> recoveryIds) {
        access.assertFinanceAccess();
        List<Long> ids=recoveryIds==null ? List.of() : recoveryIds.stream().filter(Objects::nonNull).distinct().toList();
        if(ids.isEmpty()) return Map.of();
        String placeholders=String.join(",",Collections.nCopies(ids.size(),"?"));
        List<Map<String,Object>> rows=jdbc.queryForList("SELECT r.id recovery_id,r.source_type,r.order_id,r.allocation_id,r.batch_id,"
            + "r.reason,r.recovery_status,a.order_no allocation_order_no,a.beneficiary_name,b.batch_no,b.period_month,"
            + "o.order_no car_order_no FROM dist_team_dividend_recovery r LEFT JOIN dist_income_allocation a ON a.id=r.allocation_id "
            + "LEFT JOIN dist_dividend_batch b ON b.id=r.batch_id LEFT JOIN car_order o ON o.id=r.order_id "
            + "WHERE r.id IN ("+placeholders+")",ids.toArray());
        Map<Long,Map<String,Object>> result=new HashMap<>();
        for(Map<String,Object> row:rows) result.put(num(row.get("recovery_id")),row);
        return result;
    }
    public Map<String,Object> list(int page,int size) {
        access.assertFinanceAccess(); size=Math.max(1,Math.min(size,200)); page=Math.max(1,page);
        return Map.of("records",jdbc.queryForList("SELECT r.*,a.order_no,a.beneficiary_name,b.batch_no FROM dist_team_dividend_recovery r"
            + " JOIN dist_income_allocation a ON a.id=r.allocation_id LEFT JOIN dist_dividend_batch b ON b.id=r.batch_id"
            + " ORDER BY r.id DESC LIMIT ? OFFSET ?",size,(page-1)*size),
            "total",jdbc.queryForObject("SELECT COUNT(*) FROM dist_team_dividend_recovery",Long.class));
    }

    @Transactional(readOnly=true)
    public Map<String,Object> detail(Long id) {
        access.assertFinanceAccess();
        List<Map<String,Object>> rows=jdbc.queryForList("SELECT r.*,a.order_no,a.order_id allocation_order_id,a.beneficiary_name,b.batch_no,b.period_month"
            + " FROM dist_team_dividend_recovery r LEFT JOIN dist_income_allocation a ON a.id=r.allocation_id"
            + " LEFT JOIN dist_dividend_batch b ON b.id=r.batch_id WHERE r.id=?",id);
        if(rows.isEmpty()) throw new ServiceException("团队分红追偿记录不存在");
        return rows.get(0);
    }
    @Transactional(rollbackFor=Exception.class)
    public void confirm(Long id,Long cents,String reason) {
        access.assertFinanceAccess();
        if(cents==null || cents<0 || cents>1_000_000_000_000L || reason==null || reason.isBlank() || reason.length()>500)
            throw new ServiceException("请填写有效追偿金额和处理原因");
        List<Map<String,Object>> rows=jdbc.queryForList("SELECT * FROM dist_team_dividend_recovery WHERE id=? FOR UPDATE",id);
        if(rows.size()!=1) throw new ServiceException("追偿记录不存在");
        Map<String,Object> row=rows.get(0);
        if(!"pending".equals(row.get("recovery_status"))) throw new ServiceException("追偿已确认，不能重复修改");
        jdbc.update("UPDATE dist_team_dividend_recovery SET amount_cents=?,reason=?,confirmed_by=?,confirmed_time=NOW(),recovery_status=? WHERE id=?",
            cents,reason,SecurityUtils.getUsername(),cents==0?"waived":"confirmed",id);
        collect(((Number)row.get("beneficiary_user_id")).longValue());
    }

    /** 财务确认、分红入账和提现申请共用此分配器。锁同一批正向台账，与原提现锁保持一致。 */
    @Transactional(rollbackFor=Exception.class)
    public void collect(Long userId) {
        List<DistFinanceLedger> funds=ledgerMapper.selectMonthlyDividendWithdrawableForUpdate(userId);
        List<Map<String,Object>> debts=jdbc.queryForList("SELECT * FROM dist_team_dividend_recovery WHERE beneficiary_user_id=?"
            + " AND recovery_status='confirmed' ORDER BY id FOR UPDATE",userId);
        for(Map<String,Object> debt:debts) {
            long remaining=num(debt.get("amount_cents"))-num(debt.get("recovered_cents"));
            for(DistFinanceLedger fund:funds) {
                if(remaining<=0) break;
                // 旧全额提现有 withdrawal_id 但可能没有分配项，不能将该金额用于追偿。
                if(fund.getWithdrawalId()!=null) continue;
                long occupied=jdbc.queryForObject("SELECT COALESCE(SUM(allocated_amount_cents),0) FROM dist_finance_withdrawal_item"
                    + " WHERE ledger_id=? AND allocation_status IN ('reserved','paid')",Long.class,fund.getId());
                long charged=jdbc.queryForObject("SELECT COALESCE(SUM(amount_cents),0) FROM dist_team_dividend_recovery_charge WHERE ledger_id=?",Long.class,fund.getId());
                long available=Math.max(0,fund.getAmountCents()-occupied-charged);
                long amount=Math.min(remaining,available);
                if(amount==0) continue;
                // 一次追偿对同一台账只分配一次；后来释放的提现资金可由后续台账或下一次收集处理。
                if(jdbc.queryForObject("SELECT COUNT(*) FROM dist_team_dividend_recovery_charge WHERE recovery_id=? AND ledger_id=?",Long.class,debt.get("id"),fund.getId())>0) continue;
                DistFinanceLedger reversal=new DistFinanceLedger();
                reversal.setLedgerNo("FR"+IdUtils.fastSimpleUUID().substring(0,20));
                reversal.setIdempotencyKey("team_recovery:"+debt.get("id")+":"+fund.getId());
                reversal.setLedgerType("monthly_dividend"); reversal.setBusinessType("other");
                reversal.setSourceType("team_dividend_recovery"); reversal.setSourceId(num(debt.get("id")));
                reversal.setSourceNo(fund.getSourceNo()); reversal.setBeneficiaryUserId(userId);
                reversal.setMoneyEnvironment(fund.getMoneyEnvironment());
                reversal.setBeneficiaryName(fund.getBeneficiaryName()); reversal.setAmountCents(-amount);
                reversal.setLedgerStatus("settled"); reversal.setOccurredTime(LocalDateTime.now()); reversal.setAvailableTime(LocalDateTime.now());
                reversal.setRemark("财务确认团队分红追偿，关联正向台账 "+fund.getId()); reversal.setCreateBy("team-recovery");
                ledgerMapper.insert(reversal);
                jdbc.update("INSERT INTO dist_team_dividend_recovery_charge(recovery_id,ledger_id,amount_cents,reversal_ledger_id) VALUES(?,?,?,?)",
                    debt.get("id"),fund.getId(),amount,reversal.getId());
                jdbc.update("UPDATE dist_team_dividend_recovery SET recovered_cents=recovered_cents+? WHERE id=?",amount,debt.get("id"));
                remaining-=amount;
            }
            if(remaining==0) jdbc.update("UPDATE dist_team_dividend_recovery SET recovery_status='recovered' WHERE id=?",debt.get("id"));
        }
    }

    public long charged(Long userId) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(c.amount_cents),0) FROM dist_team_dividend_recovery_charge c"
            + " JOIN dist_team_dividend_recovery r ON r.id=c.recovery_id WHERE r.beneficiary_user_id=?",Long.class,userId);
    }
    public Map<Long,Long> charges(List<Long> ids) {
        Map<Long,Long> result=new HashMap<>(); if(ids.isEmpty()) return result;
        for(Map<String,Object> row:jdbc.queryForList("SELECT ledger_id,SUM(amount_cents) amount FROM dist_team_dividend_recovery_charge WHERE ledger_id IN ("
            +String.join(",",Collections.nCopies(ids.size(),"?"))+") GROUP BY ledger_id",ids.toArray()))
            result.put(num(row.get("ledger_id")),num(row.get("amount")));
        return result;
    }
    private long num(Object value) {return value==null?0:((Number)value).longValue();}
}
