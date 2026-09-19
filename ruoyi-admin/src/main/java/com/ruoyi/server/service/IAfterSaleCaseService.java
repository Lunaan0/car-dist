package com.ruoyi.server.service;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.dto.AfterSaleCaseCreateDTO;
import com.ruoyi.server.entity.dto.AfterSaleCaseHandleDTO;
import com.ruoyi.server.entity.dto.AfterSaleCaseQueryDTO;
import com.ruoyi.server.entity.dto.AfterSaleMaintenanceCompleteDTO;
import com.ruoyi.server.entity.dto.AfterSaleRescueCompleteDTO;
import com.ruoyi.server.entity.vo.AfterSaleCaseVO;
import com.ruoyi.server.entity.vo.AfterSaleWorkbenchVO;
public interface IAfterSaleCaseService {
    IPage<AfterSaleCaseVO> listCases(AfterSaleCaseQueryDTO queryDTO);
    AfterSaleCaseVO getCase(Long caseId);
    Long createCase(AfterSaleCaseCreateDTO createDTO);
    void handleCase(AfterSaleCaseHandleDTO handleDTO);
    void completeMaintenance(AfterSaleMaintenanceCompleteDTO completeDTO);
    void completeRescue(AfterSaleRescueCompleteDTO completeDTO);
    AfterSaleWorkbenchVO getWorkbench();
}
