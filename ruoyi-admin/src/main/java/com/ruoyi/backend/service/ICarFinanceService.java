package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.FinanceCaseQueryDTO;
import com.ruoyi.backend.entity.dto.FinanceCaseSaveDTO;
import com.ruoyi.backend.entity.dto.FinanceCaseTransitionDTO;
import com.ruoyi.backend.entity.dto.FinanceRepaymentRegisterDTO;
import com.ruoyi.backend.entity.dto.FinanceMaterialReviewDTO;
import com.ruoyi.backend.entity.vo.FinanceCaseVO;
import com.ruoyi.backend.entity.vo.FinanceLoanOrderOptionVO;

import java.util.List;

public interface ICarFinanceService {
    IPage<FinanceCaseVO> listCases(FinanceCaseQueryDTO queryDTO);
    FinanceCaseVO getCase(Long financeCaseId);
    List<FinanceLoanOrderOptionVO> listLoanOrderOptions();
    Long saveCase(FinanceCaseSaveDTO saveDTO);
    void transition(FinanceCaseTransitionDTO transitionDTO);
    void reviewMaterial(FinanceMaterialReviewDTO reviewDTO);
    void registerRepayment(FinanceRepaymentRegisterDTO registerDTO);
}
