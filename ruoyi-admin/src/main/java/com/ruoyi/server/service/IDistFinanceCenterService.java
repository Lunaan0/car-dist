package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.domain.BusinessOutbox;
import com.ruoyi.server.entity.dto.FinanceLedgerQueryDTO;
import com.ruoyi.server.entity.dto.FinanceLedgerReverseDTO;
import com.ruoyi.server.entity.dto.FinanceAuditDTO;
import com.ruoyi.server.entity.dto.FinanceSettlementCreateDTO;
import com.ruoyi.server.entity.dto.FinanceWithdrawalCreateDTO;
import com.ruoyi.server.entity.dto.FinanceWithdrawalQueryDTO;
import com.ruoyi.server.entity.dto.FinanceLedgerAdjustmentDTO;
import com.ruoyi.server.entity.vo.FinanceOverviewVO;
import com.ruoyi.server.entity.vo.FinanceReconciliationVO;
import com.ruoyi.server.entity.vo.FinanceLedgerVO;
import com.ruoyi.server.entity.vo.FinanceLedgerSourceDetailVO;
import com.ruoyi.server.entity.vo.FinanceSettlementVO;
import com.ruoyi.server.entity.vo.FinanceWithdrawalVO;
import com.ruoyi.server.entity.vo.FinanceRecordResolutionVO;
import com.ruoyi.server.entity.vo.FinanceRecordDetailVO;
import com.ruoyi.server.entity.dto.FinanceSettlementTaxReviewQueryDTO;
import com.ruoyi.server.entity.dto.FinanceSettlementTaxItemSaveDTO;
import com.ruoyi.server.entity.vo.FinanceSettlementTaxReviewVO;

import java.time.LocalDate;
import com.ruoyi.server.entity.vo.AppWithdrawalPayoutActionVO;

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
    FinanceLedgerSourceDetailVO getLedgerSourceDetail(Long id);
    void reverseLedger(Long id, FinanceLedgerReverseDTO dto);
    IPage<FinanceSettlementVO> listSettlement(Integer pageNum, Integer pageSize, String ledgerType);
    IPage<FinanceWithdrawalVO> listWithdrawal(FinanceWithdrawalQueryDTO query);
    Long createSettlement(FinanceSettlementCreateDTO dto);
    FinanceRecordResolutionVO ensureSettlement(FinanceSettlementCreateDTO dto);
    FinanceRecordDetailVO getSettlementDetail(Long id);
    FinanceSettlementTaxReviewVO getSettlementTaxReview(Long id, FinanceSettlementTaxReviewQueryDTO query);
    FinanceSettlementTaxReviewVO saveSettlementTaxReview(Long id, FinanceSettlementTaxItemSaveDTO dto);
    void auditSettlement(Long id, FinanceAuditDTO dto);
    Long createWithdrawal(FinanceWithdrawalCreateDTO dto);
    FinanceRecordResolutionVO ensureWithdrawal(FinanceWithdrawalCreateDTO dto);
    FinanceRecordDetailVO getWithdrawalDetail(Long id);

    /**
     * 提现审核只允许做通过或驳回，付款动作必须进入独立的付款入口。
     * 这样审核权限不能被复用为资金支付权限。
     */
    void auditWithdrawal(Long id, FinanceAuditDTO dto);

    /**
     * 提现付款只允许做付款或付款取消，调用方必须具有独立付款权限。
     */
    void payWithdrawal(Long id, FinanceAuditDTO dto);
    void startOnlinePayout(Long withdrawalId);
    void recordOnlinePayoutAttempt(Long payoutId, String leaseToken);
    void requestOnlinePayoutCancellation(Long withdrawalId);
    void settleOnlinePayout(Long payoutId);

    void startWechatTransfer(Long id);
    void queryWechatTransfer(Long id);
    void closeWechatTransfer(Long id, String reason);
    AppWithdrawalPayoutActionVO getWechatConfirmation(Long id, Long applicantUserId);
    AppWithdrawalPayoutActionVO refreshWechatTransfer(Long id, Long applicantUserId);

    /** 创建有审计来源的财务调账台账，不直接改写历史台账金额。 */
    Long createLedgerAdjustment(FinanceLedgerAdjustmentDTO dto);
}
