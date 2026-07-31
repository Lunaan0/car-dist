package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.backend.entity.domain.DistRescueService;
import com.ruoyi.backend.entity.vo.DistRescueServiceManageVO;
import com.ruoyi.backend.enums.ServiceTechnicianSkill;
import com.ruoyi.backend.mapper.DistRescueServiceMapper;
import com.ruoyi.backend.service.IDistRescueServiceService;
import org.springframework.stereotype.Service;
import org.springframework.beans.BeanUtils;

import java.util.Arrays;
import java.util.List;

@Service
public class DistRescueServiceServiceImpl extends ServiceImpl<DistRescueServiceMapper, DistRescueService> implements IDistRescueServiceService {

    @Override
    public IPage<DistRescueServiceManageVO> listPage(Integer pageNum, Integer pageSize, String serviceName, String status) {
        Page<DistRescueService> page = new Page<>(PageUtils.normalizePageNum(pageNum),
            PageUtils.normalizePageSize(pageSize, 10, 100));
        LambdaQueryWrapper<DistRescueService> wrapper = new LambdaQueryWrapper<>();
        wrapper.like(StringUtils.isNotEmpty(serviceName), DistRescueService::getServiceName, serviceName);
        wrapper.eq(StringUtils.isNotEmpty(status), DistRescueService::getStatus, status);
        wrapper.orderByAsc(DistRescueService::getSortOrder);
        wrapper.orderByDesc(DistRescueService::getCreateTime);
        return page(page, wrapper).convert(this::toManageVO);
    }

    @Override
    public List<DistRescueService> listAll(String serviceName, String status) {
        LambdaQueryWrapper<DistRescueService> wrapper = new LambdaQueryWrapper<>();
        wrapper.like(StringUtils.isNotEmpty(serviceName), DistRescueService::getServiceName, serviceName);
        wrapper.eq(StringUtils.isNotEmpty(status), DistRescueService::getStatus, status);
        wrapper.orderByAsc(DistRescueService::getSortOrder);
        return list(wrapper);
    }

    @Override
    public List<DistRescueServiceManageVO> listManageAll(String serviceName, String status) {
        return listAll(serviceName, status).stream().map(this::toManageVO).toList();
    }

    @Override
    public DistRescueServiceManageVO getManageInfo(Long id) {
        DistRescueService service = getById(id);
        if (service == null) {
            throw new ServiceException("救援服务不存在");
        }
        return toManageVO(service);
    }

    private DistRescueServiceManageVO toManageVO(DistRescueService service) {
        DistRescueServiceManageVO vo = new DistRescueServiceManageVO();
        BeanUtils.copyProperties(service, vo);
        return vo;
    }

    @Override
    public DistRescueService getByServiceName(String serviceName) {
        return getOne(new LambdaQueryWrapper<DistRescueService>()
                .eq(DistRescueService::getServiceName, serviceName));
    }

    @Override
    public void addService(DistRescueService entity) {
        checkNameUnique(entity);
        entity.setCreateBy(SecurityUtils.getUsername());
        if (StringUtils.isEmpty(entity.getStatus())) {
            entity.setStatus("0");
        }
        validateRequiredSkillCodes(entity.getRequiredSkillCodes(), entity.getStatus());
        if (!save(entity)) {
            throw new ServiceException("新增救援服务失败");
        }
    }

    @Override
    public void editService(DistRescueService entity) {
        checkNameUnique(entity);
        entity.setUpdateBy(SecurityUtils.getUsername());
        validateRequiredSkillCodes(entity.getRequiredSkillCodes(), entity.getStatus());
        if (!updateById(entity)) {
            throw new ServiceException("修改救援服务失败");
        }
    }

    @Override
    public void removeService(Long[] ids) {
        if (!removeByIds(Arrays.asList(ids))) {
            throw new ServiceException("删除救援服务失败");
        }
    }

    private void checkNameUnique(DistRescueService entity) {
        Long id = StringUtils.isNull(entity.getId()) ? -1L : entity.getId();
        DistRescueService exist = getOne(new LambdaQueryWrapper<DistRescueService>()
                .eq(DistRescueService::getServiceName, entity.getServiceName())
                .ne(DistRescueService::getId, id));
        if (StringUtils.isNotNull(exist)) {
            throw new ServiceException("救援服务名称'" + entity.getServiceName() + "'已存在");
        }
    }

    private void validateRequiredSkillCodes(String requiredSkillCodes, String status) {
        if (!"0".equals(status)) {
            return;
        }
        if (StringUtils.isEmpty(requiredSkillCodes)) {
            throw new ServiceException("启用的救援服务必须配置必需技能");
        }
        boolean hasRescueSkill = false;
        for (String rawCode : requiredSkillCodes.split(",")) {
            ServiceTechnicianSkill skill = ServiceTechnicianSkill.fromCode(rawCode);
            if (skill == null || (!"RESCUE".equals(skill.getServiceDomain()) && !"SPECIAL".equals(skill.getServiceDomain()))) {
                throw new ServiceException("救援服务只能配置有效的救援或专项技能");
            }
            hasRescueSkill = hasRescueSkill || "RESCUE".equals(skill.getServiceDomain());
        }
        if (!hasRescueSkill) {
            throw new ServiceException("救援服务至少需要配置一项道路救援基础技能，专项能力仅可作为附加条件");
        }
    }
}
