package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.dto.ServiceTechnicianApplyDTO;
import com.ruoyi.backend.entity.dto.ServiceTechnicianAuditDTO;
import com.ruoyi.backend.entity.dto.TechnicianLocationUpdateDTO;
import com.ruoyi.backend.entity.dto.ServiceTechnicianOrderPageDTO;
import com.ruoyi.backend.entity.dto.ServiceTechnicianRatingUpdateDTO;
import com.ruoyi.backend.entity.vo.ServiceTechnicianSkillOptionVO;
import com.ruoyi.backend.entity.vo.ServiceTechnicianPerformanceVO;
import com.ruoyi.backend.entity.vo.DistServiceTechnicianManageVO;
import com.ruoyi.backend.entity.vo.DistServiceTechnicianDetailVO;
import com.ruoyi.backend.entity.vo.DistServiceTechnicianRatingLogVO;
import com.ruoyi.backend.entity.vo.ServiceTechnicianOrderVO;
import com.ruoyi.backend.entity.vo.ServiceTechnicianRatingVO;

import java.util.Collection;
import java.util.List;

public interface IDistServiceTechnicianService extends IService<DistServiceTechnician> {
    IPage<DistServiceTechnicianManageVO> listManagePage(Integer pageNum, Integer pageSize, String auditStatus, String keyword);
    DistServiceTechnicianDetailVO getManageDetail(Long id);
    IPage<ServiceTechnicianOrderVO> listManageOrders(Long technicianId, ServiceTechnicianOrderPageDTO query);
    IPage<DistServiceTechnicianRatingLogVO> listRatingLogs(Long technicianId, Integer pageNum, Integer pageSize);
    ServiceTechnicianRatingVO adjustRating(Long technicianId, ServiceTechnicianRatingUpdateDTO dto);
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
}
