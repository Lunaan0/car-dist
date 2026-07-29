package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.dto.ServiceTechnicianApplyDTO;
import com.ruoyi.backend.entity.dto.ServiceTechnicianAuditDTO;
import com.ruoyi.backend.entity.vo.ServiceTechnicianSkillOptionVO;

import java.util.Collection;
import java.util.List;

public interface IDistServiceTechnicianService extends IService<DistServiceTechnician> {
    IPage<DistServiceTechnician> listManagePage(Integer pageNum, Integer pageSize, String auditStatus, String keyword);
    DistServiceTechnician getManageDetail(Long id);
    DistServiceTechnician apply(Long userId, ServiceTechnicianApplyDTO dto);
    DistServiceTechnician getMyProfile(Long userId);
    void audit(ServiceTechnicianAuditDTO dto);
    void updateServiceStatus(Long technicianId, String serviceStatus);
    void updateProfile(Long technicianId, String serviceArea, Integer workYears);
    List<DistServiceTechnician> listAssignable(String serviceType);
    DistServiceTechnician requireAssignable(Long technicianId, String serviceType);
    DistServiceTechnician requireAssignable(Long technicianId, String serviceType, Collection<String> requiredSkillCodes);
    boolean hasApprovedSkills(Long technicianId, Collection<String> requiredSkillCodes);
    DistServiceTechnician requireApprovedByUserId(Long userId);
    List<ServiceTechnicianSkillOptionVO> listSkillOptions();
}
