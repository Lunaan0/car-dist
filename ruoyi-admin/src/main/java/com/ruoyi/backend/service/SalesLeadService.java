package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.SalesLeadCreateDTO;
import com.ruoyi.backend.entity.dto.SalesLeadInterestCreateDTO;
import com.ruoyi.backend.entity.dto.SalesLeadLedgerQueryDTO;
import com.ruoyi.backend.entity.dto.SalesLeadPlanCreateDTO;
import com.ruoyi.backend.entity.dto.SalesLeadPlanExecuteDTO;
import com.ruoyi.backend.entity.dto.SalesLeadQueryDTO;
import com.ruoyi.backend.entity.dto.SalesLeadStatusUpdateDTO;
import com.ruoyi.backend.entity.vo.SalesLeadDetailVO;
import com.ruoyi.backend.entity.vo.SalesLeadLedgerVO;
import com.ruoyi.backend.entity.vo.SalesLeadListVO;

/** 业务员门店意向客户线索管理服务。 */
public interface SalesLeadService {
    IPage<SalesLeadListVO> listForSalesman(Long salesmanId, SalesLeadQueryDTO queryDTO);
    IPage<SalesLeadListVO> listUnassignedForSalesman(Long salesmanId, SalesLeadQueryDTO queryDTO);
    IPage<SalesLeadLedgerVO> listLedgerForSalesman(Long salesmanId, SalesLeadLedgerQueryDTO queryDTO);
    SalesLeadDetailVO getDetailForSalesman(Long salesmanId, Long leadId);
    Long createForSalesman(Long salesmanId, SalesLeadCreateDTO createDTO);
    Long createStoreInterest(Long customerId, SalesLeadInterestCreateDTO createDTO);
    Long createPlan(Long salesmanId, Long leadId, SalesLeadPlanCreateDTO createDTO);
    void claimUnassignedLead(Long salesmanId, Long leadId);
    Long executePlan(Long salesmanId, Long planId, SalesLeadPlanExecuteDTO executeDTO);
    void updateStatusForSalesman(Long salesmanId, Long leadId, SalesLeadStatusUpdateDTO updateDTO);

    /**
     * 将客户在指定门店创建的购车订单同步为已下单线索。
     *
     * <p>该方法仅供订单领域在同一事务内调用，不接受 App 客户端传入的负责人或门店归属。</p>
     */
    void syncOrderedLead(CarOrder order, DistUser customer);
}
