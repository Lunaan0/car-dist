package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.FinanceCaseQueryDTO;
import com.ruoyi.backend.entity.dto.FinanceCaseSaveDTO;
import com.ruoyi.backend.entity.dto.FinanceCaseTransitionDTO;
import com.ruoyi.backend.entity.dto.FinanceRepaymentRegisterDTO;
import com.ruoyi.backend.entity.dto.FinanceMaterialReviewDTO;
import com.ruoyi.backend.entity.dto.FinanceMaterialSupplementDTO;
import com.ruoyi.backend.entity.vo.FinanceCaseVO;
import com.ruoyi.backend.entity.vo.FinanceCaseOverviewVO;
import com.ruoyi.backend.entity.vo.FinanceLoanOrderOptionVO;

import java.util.List;

public interface ICarFinanceService {
    IPage<FinanceCaseVO> listCases(FinanceCaseQueryDTO queryDTO);
    FinanceCaseOverviewVO getOverview();
    FinanceCaseVO getCase(Long financeCaseId);
    List<FinanceLoanOrderOptionVO> listLoanOrderOptions();
    Long saveCase(FinanceCaseSaveDTO saveDTO);
    void transition(FinanceCaseTransitionDTO transitionDTO);
    void reviewMaterial(FinanceMaterialReviewDTO reviewDTO);
    void supplementMaterial(FinanceMaterialSupplementDTO supplementDTO);

    /** 金融后台登记车主通过银行渠道完成的正常还款，不允许附带转介绍抵扣。 */
    void registerRepayment(FinanceRepaymentRegisterDTO registerDTO);

    /** 汇总登记当前期次后所有未还期次的合同应还金额，不写入还款台账。 */
    long previewRemainingRepaymentAmount(Long repaymentRecordId);

    /**
     * 转介绍月供工单完成真实付款及凭证校验后使用的内部入口。
     * Controller 不暴露该方法，避免普通还款登记绕过权益工单直接写入抵扣金额。
     */
    long registerCompanyRepayment(FinanceRepaymentRegisterDTO registerDTO);

    /** 校验订单和当前人员的数据范围后，返回该订单唯一的私有资料目录。 */
    String getMaterialUploadFolder(Long orderId);

    /**
     * 仅为指定且当前人员有权访问的金融档案资料生成短时读取地址。
     */
    String getPresignedMaterialUrl(Long financeCaseId, String objectKey);

    /** 按资料记录校验数据权限后，生成携带原文件名的强制下载地址。 */
    String getPresignedMaterialDownloadUrl(Long materialId);
}
