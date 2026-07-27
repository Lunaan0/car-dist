package com.ruoyi.backend.service;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.AfterSaleCaseCreateDTO;
import com.ruoyi.backend.entity.dto.AfterSaleCaseHandleDTO;
import com.ruoyi.backend.entity.dto.AfterSaleCaseQueryDTO;
import com.ruoyi.backend.entity.dto.AfterSaleMaintenanceCompleteDTO;
import com.ruoyi.backend.entity.dto.AfterSaleRescueCompleteDTO;
import com.ruoyi.backend.entity.vo.AfterSaleCaseVO;
import com.ruoyi.backend.entity.vo.AfterSaleWorkbenchVO;
public interface IAfterSaleCaseService {
    IPage<AfterSaleCaseVO> listCases(AfterSaleCaseQueryDTO queryDTO);
    AfterSaleCaseVO getCase(Long caseId);
    Long createCase(AfterSaleCaseCreateDTO createDTO);
    void handleCase(AfterSaleCaseHandleDTO handleDTO);
    void completeMaintenance(AfterSaleMaintenanceCompleteDTO completeDTO);
    void completeRescue(AfterSaleRescueCompleteDTO completeDTO);
    AfterSaleWorkbenchVO getWorkbench();
}
