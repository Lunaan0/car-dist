package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.domain.DistFinanceSettlement;
import com.ruoyi.backend.entity.domain.DistFinanceWithdrawal;
import com.ruoyi.backend.entity.dto.FinanceLedgerQueryDTO;
import com.ruoyi.backend.entity.dto.FinanceLedgerReverseDTO;
import com.ruoyi.backend.entity.dto.FinanceAuditDTO;
import com.ruoyi.backend.entity.dto.FinanceSettlementCreateDTO;
import com.ruoyi.backend.entity.dto.FinanceWithdrawalCreateDTO;
import com.ruoyi.backend.entity.vo.FinanceOverviewVO;
import com.ruoyi.backend.entity.vo.FinanceReconciliationVO;

import java.time.LocalDate;

public interface IDistFinanceCenterService {
    /**
     * 同步已满足完成条件的业务到财务台账。
     * <p>同步时才读取当前分佣规则并把金额、比例快照固化到台账；已经生成的订单佣金不会被重新计算。</p>
     */
    void syncBusinessLedgers();

    FinanceOverviewVO getOverview();
    FinanceReconciliationVO getReconciliation(LocalDate beginDate, LocalDate endDate);
    IPage<DistFinanceLedger> listLedger(FinanceLedgerQueryDTO query);
    void reverseLedger(Long id, FinanceLedgerReverseDTO dto);
    IPage<DistFinanceSettlement> listSettlement(Integer pageNum, Integer pageSize);
    IPage<DistFinanceWithdrawal> listWithdrawal(Integer pageNum, Integer pageSize);
    Long createSettlement(FinanceSettlementCreateDTO dto);
    void auditSettlement(Long id, FinanceAuditDTO dto);
    Long createWithdrawal(FinanceWithdrawalCreateDTO dto);
    void auditWithdrawal(Long id, FinanceAuditDTO dto);
}
