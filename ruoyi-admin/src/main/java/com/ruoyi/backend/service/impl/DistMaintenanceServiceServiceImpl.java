package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.backend.entity.domain.DistMaintenanceService;
import com.ruoyi.backend.entity.vo.DistMaintenanceServiceManageVO;
import com.ruoyi.backend.entity.dto.DistMaintenanceServicePageDTO;
import com.ruoyi.backend.enums.MaintenanceServiceType;
import com.ruoyi.backend.enums.ServiceTechnicianSkill;
import com.ruoyi.backend.mapper.DistMaintenanceServiceMapper;
import com.ruoyi.backend.service.IDistMaintenanceServiceService;
import org.springframework.stereotype.Service;
import org.springframework.beans.BeanUtils;

import java.util.List;

@Service
public class DistMaintenanceServiceServiceImpl extends ServiceImpl<DistMaintenanceServiceMapper, DistMaintenanceService> implements IDistMaintenanceServiceService {

    @Override
    public IPage<DistMaintenanceServiceManageVO> listPage(DistMaintenanceServicePageDTO pageDTO) {
        Integer pageNum = PageUtils.normalizePageNum(pageDTO.getPageNum());
        Integer pageSize = PageUtils.normalizePageSize(pageDTO.getPageSize(), 10, 100);
        Page<DistMaintenanceService> page = new Page<>(pageNum, pageSize);

        LambdaQueryWrapper<DistMaintenanceService> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(DistMaintenanceService::getDelFlag, "0");
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getServiceName()), DistMaintenanceService::getServiceName, pageDTO.getServiceName());
        queryWrapper.eq(StringUtils.isNotEmpty(pageDTO.getStatus()), DistMaintenanceService::getStatus, pageDTO.getStatus());
        queryWrapper.orderByAsc(DistMaintenanceService::getSortOrder);
        queryWrapper.orderByDesc(DistMaintenanceService::getCreateTime);
        return page(page, queryWrapper).convert(this::toManageVO);
    }

    @Override
    public DistMaintenanceServiceManageVO getManageInfo(Long id) {
        DistMaintenanceService service = getById(id);
        if (service == null) {
            throw new ServiceException("维保服务不存在");
        }
        return toManageVO(service);
    }

    private DistMaintenanceServiceManageVO toManageVO(DistMaintenanceService service) {
        DistMaintenanceServiceManageVO vo = new DistMaintenanceServiceManageVO();
        BeanUtils.copyProperties(service, vo);
        return vo;
    }

    @Override
    public List<DistMaintenanceService> listEnabledServices() {
        return list(new LambdaQueryWrapper<DistMaintenanceService>()
            .eq(DistMaintenanceService::getDelFlag, "0")
            .eq(DistMaintenanceService::getStatus, "0")
            .orderByAsc(DistMaintenanceService::getSortOrder)
            .orderByDesc(DistMaintenanceService::getCreateTime));
    }

    @Override
    public void addDistMaintenanceService(DistMaintenanceService distMaintenanceService) {
        if (!checkServiceNameUnique(distMaintenanceService)) {
            throw new ServiceException("新增服务项'" + distMaintenanceService.getServiceName() + "'失败，服务名称已存在");
        }
        distMaintenanceService.setCreateBy(SecurityUtils.getUsername());
        distMaintenanceService.setDelFlag("0");
        if (StringUtils.isEmpty(distMaintenanceService.getStatus())) {
            distMaintenanceService.setStatus("0");
        }
        applyServiceType(distMaintenanceService);
        validateRequiredSkillCodes(distMaintenanceService.getRequiredSkillCodes(), distMaintenanceService.getStatus());
        boolean success = save(distMaintenanceService);
        if (!success) {
            throw new ServiceException("新增服务项失败");
        }
    }

    @Override
    public void editDistMaintenanceService(DistMaintenanceService distMaintenanceService) {
        if (!checkServiceNameUnique(distMaintenanceService)) {
            throw new ServiceException("修改服务项'" + distMaintenanceService.getServiceName() + "'失败，服务名称已存在");
        }
        distMaintenanceService.setUpdateBy(SecurityUtils.getUsername());
        applyServiceType(distMaintenanceService);
        validateRequiredSkillCodes(distMaintenanceService.getRequiredSkillCodes(), distMaintenanceService.getStatus());
        boolean success = updateById(distMaintenanceService);
        if (!success) {
            throw new ServiceException("修改服务项失败");
        }
    }

    @Override
    public void removeDistMaintenanceService(Long[] ids) {
        for (Long id : ids) {
            DistMaintenanceService entity = new DistMaintenanceService();
            entity.setId(id);
            entity.setDelFlag("1");
            updateById(entity);
        }
    }

    private boolean checkServiceNameUnique(DistMaintenanceService distMaintenanceService) {
        Long id = StringUtils.isNull(distMaintenanceService.getId()) ? -1L : distMaintenanceService.getId();
        DistMaintenanceService info = getOne(new LambdaQueryWrapper<DistMaintenanceService>()
            .eq(DistMaintenanceService::getServiceName, distMaintenanceService.getServiceName())
            .eq(DistMaintenanceService::getDelFlag, "0")
            .ne(DistMaintenanceService::getId, id));
        return StringUtils.isNull(info);
    }

    private void validateRequiredSkillCodes(String requiredSkillCodes, String status) {
        if (!"0".equals(status)) {
            return;
        }
        if (StringUtils.isEmpty(requiredSkillCodes)) {
            throw new ServiceException("启用的维保服务必须配置必需技能");
        }
        for (String rawCode : requiredSkillCodes.split(",")) {
            ServiceTechnicianSkill skill = ServiceTechnicianSkill.fromCode(rawCode);
            if (skill == null || (!"MAINTENANCE".equals(skill.getServiceDomain()) && !"SPECIAL".equals(skill.getServiceDomain()))) {
                throw new ServiceException("维保服务只能配置有效的维保或专项技能");
            }
        }
    }

    /**
     * 将运营人员明确选择的固定服务类型转换为派单技能。前端传入的 requiredSkillCodes 不参与决定，
     * 防止通过接口绕过类型选择或留下与类型不一致的技能要求。
     */
    private void applyServiceType(DistMaintenanceService service) {
        MaintenanceServiceType serviceType = MaintenanceServiceType.fromCode(service.getServiceType());
        if (serviceType == null) {
            throw new ServiceException("请选择有效的服务类型");
        }
        service.setServiceType(serviceType.name());
        service.setRequiredSkillCodes(serviceType.getRequiredSkillCodes());
    }
}
