package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.server.entity.domain.DistServiceTechnician;
import com.ruoyi.server.entity.dto.ServiceTechnicianApplyDTO;
import com.ruoyi.server.entity.dto.ServiceTechnicianAuditDTO;
import com.ruoyi.server.entity.dto.TechnicianLocationUpdateDTO;
import com.ruoyi.server.entity.dto.ServiceTechnicianOrderPageDTO;
import com.ruoyi.server.entity.vo.ServiceTechnicianSkillOptionVO;
import com.ruoyi.server.entity.vo.ServiceTechnicianApplicationTypeVO;
import com.ruoyi.server.entity.vo.ServiceTechnicianPerformanceVO;
import com.ruoyi.server.entity.vo.DistServiceTechnicianManageVO;
import com.ruoyi.server.entity.vo.DistServiceTechnicianDetailVO;
import com.ruoyi.server.entity.vo.ServiceTechnicianOrderVO;

import java.util.Collection;
import java.util.List;

public interface IDistServiceTechnicianService extends IService<DistServiceTechnician> {
    IPage<DistServiceTechnicianManageVO> listManagePage(Integer pageNum, Integer pageSize, String auditStatus, String keyword);
    DistServiceTechnicianDetailVO getManageDetail(Long id);
    IPage<ServiceTechnicianOrderVO> listManageOrders(Long technicianId, ServiceTechnicianOrderPageDTO query);
    DistServiceTechnician apply(Long userId, ServiceTechnicianApplyDTO dto);
    DistServiceTechnician getMyProfile(Long userId);
    void audit(ServiceTechnicianAuditDTO dto);
    void updateSkillServiceStatus(Long technicianId, Long skillId, String serviceStatus);
    void updateProfile(Long technicianId, String serviceArea, Integer workYears);
    List<DistServiceTechnician> listAssignable(String serviceType);
    DistServiceTechnician requireAssignable(Long technicianId, String serviceType);
    DistServiceTechnician requireAssignable(Long technicianId, String serviceType, Collection<String> requiredSkillCodes);
    /** 在当前事务内锁定技师档案后重新校验派单资格，避免资格变更与派单并发穿透。 */
    DistServiceTechnician requireAssignableForUpdate(Long technicianId, String serviceType,
                                                     Collection<String> requiredSkillCodes);
    boolean isOrderTypeAssignable(Long technicianId, String orderType);
    void requireOrderTypeAssignable(Long technicianId, String orderType);
    boolean hasApprovedSkills(Long technicianId, Collection<String> requiredSkillCodes);
    DistServiceTechnician requireApprovedByUserId(Long userId);
    ServiceTechnicianPerformanceVO getLivePerformance(Long technicianId);
    void updateCurrentLocation(Long userId, TechnicianLocationUpdateDTO dto);
    List<ServiceTechnicianSkillOptionVO> listSkillOptions();
    List<ServiceTechnicianApplicationTypeVO> listApplicationTypes();
}
