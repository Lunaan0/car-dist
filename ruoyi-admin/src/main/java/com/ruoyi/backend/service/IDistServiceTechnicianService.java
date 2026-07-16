package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.dto.ServiceTechnicianApplyDTO;
import com.ruoyi.backend.entity.dto.ServiceTechnicianAuditDTO;

import java.util.List;

public interface IDistServiceTechnicianService extends IService<DistServiceTechnician> {
    DistServiceTechnician apply(Long userId, ServiceTechnicianApplyDTO dto);
    DistServiceTechnician getMyProfile(Long userId);
    void audit(ServiceTechnicianAuditDTO dto);
    void updateServiceStatus(Long technicianId, String serviceStatus);
    List<DistServiceTechnician> listAssignable(String serviceType);
    DistServiceTechnician requireAssignable(Long technicianId, String serviceType);
    DistServiceTechnician requireApprovedByUserId(Long userId);
}
