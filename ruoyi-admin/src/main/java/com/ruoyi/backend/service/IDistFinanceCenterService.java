package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.domain.DistFinanceSettlement;
import com.ruoyi.backend.entity.domain.DistFinanceWithdrawal;
import com.ruoyi.backend.entity.dto.FinanceLedgerQueryDTO;
import com.ruoyi.backend.entity.dto.FinanceAuditDTO;
import com.ruoyi.backend.entity.dto.FinanceSettlementCreateDTO;
import com.ruoyi.backend.entity.dto.FinanceWithdrawalCreateDTO;
import com.ruoyi.backend.entity.vo.FinanceOverviewVO;

public interface IDistFinanceCenterService {
    FinanceOverviewVO getOverview();
    IPage<DistFinanceLedger> listLedger(FinanceLedgerQueryDTO query);
    IPage<DistFinanceSettlement> listSettlement(Integer pageNum, Integer pageSize);
    IPage<DistFinanceWithdrawal> listWithdrawal(Integer pageNum, Integer pageSize);
    Long createSettlement(FinanceSettlementCreateDTO dto);
    void auditSettlement(Long id, FinanceAuditDTO dto);
    Long createWithdrawal(FinanceWithdrawalCreateDTO dto);
    void auditWithdrawal(Long id, FinanceAuditDTO dto);
}
