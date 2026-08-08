package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.BusinessOutbox;
import com.ruoyi.backend.entity.dto.FinanceLedgerQueryDTO;
import com.ruoyi.backend.entity.dto.FinanceLedgerReverseDTO;
import com.ruoyi.backend.entity.dto.FinanceAuditDTO;
import com.ruoyi.backend.entity.dto.FinanceSettlementCreateDTO;
import com.ruoyi.backend.entity.dto.FinanceWithdrawalCreateDTO;
import com.ruoyi.backend.entity.dto.FinanceWithdrawalQueryDTO;
import com.ruoyi.backend.entity.dto.FinanceLedgerAdjustmentDTO;
import com.ruoyi.backend.entity.vo.FinanceOverviewVO;
import com.ruoyi.backend.entity.vo.FinanceReconciliationVO;
import com.ruoyi.backend.entity.vo.FinanceLedgerVO;
import com.ruoyi.backend.entity.vo.FinanceSettlementVO;
import com.ruoyi.backend.entity.vo.FinanceWithdrawalVO;

import java.time.LocalDate;

public interface IDistFinanceCenterService {
    /**
     * 同步已满足完成条件的业务到财务台账。
     * <p>同步时才读取当前分佣规则并把金额、比例快照固化到台账；已经生成的订单佣金不会被重新计算。</p>
     */
    void syncBusinessLedgers();

    /**
     * 按业务事件定点同步财务台账。
     * <p>正常生产链路必须使用事件携带的聚合主键读取单笔业务，不能退化为全表补偿扫描。</p>
     */
    void onBusinessEvent(BusinessOutbox event);

    /** 按配置周期汇总可结算台账，生成待财务确认的结算单。 */
    int createScheduledSettlements(LocalDate runDate);

    FinanceOverviewVO getOverview();
    FinanceReconciliationVO getReconciliation(LocalDate beginDate, LocalDate endDate);
    IPage<FinanceLedgerVO> listLedger(FinanceLedgerQueryDTO query);
    void reverseLedger(Long id, FinanceLedgerReverseDTO dto);
    IPage<FinanceSettlementVO> listSettlement(Integer pageNum, Integer pageSize);
    IPage<FinanceWithdrawalVO> listWithdrawal(FinanceWithdrawalQueryDTO query);
    Long createSettlement(FinanceSettlementCreateDTO dto);
    void auditSettlement(Long id, FinanceAuditDTO dto);
    Long createWithdrawal(FinanceWithdrawalCreateDTO dto);
    void auditWithdrawal(Long id, FinanceAuditDTO dto);

    /** 创建有审计来源的财务调账台账，不直接改写历史台账金额。 */
    Long createLedgerAdjustment(FinanceLedgerAdjustmentDTO dto);
}
