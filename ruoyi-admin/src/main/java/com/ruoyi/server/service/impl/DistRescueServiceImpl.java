package com.ruoyi.server.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.server.entity.domain.DistRescueService;
import com.ruoyi.server.entity.vo.DistRescueServiceManageVO;
import com.ruoyi.server.enums.ServiceTechnicianSkill;
import com.ruoyi.server.mapper.DistRescueServiceMapper;
import com.ruoyi.server.service.IDistRescueService;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.beans.BeanUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DistRescueServiceImpl extends ServiceImpl<DistRescueServiceMapper, DistRescueService> implements IDistRescueService {

    private final ObjectStorageService objectStorageService;

    @Override
    public IPage<DistRescueServiceManageVO> listPage(Integer pageNum, Integer pageSize, String serviceName, String status) {
        Page<DistRescueService> page = new Page<>(PageUtils.normalizePageNum(pageNum),
            PageUtils.normalizePageSize(pageSize, 10, 100));
        LambdaQueryWrapper<DistRescueService> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DistRescueService::getDelFlag, "0");
        wrapper.like(StringUtils.isNotEmpty(serviceName), DistRescueService::getServiceName, serviceName);
        wrapper.eq(StringUtils.isNotEmpty(status), DistRescueService::getStatus, status);
        wrapper.orderByAsc(DistRescueService::getSortOrder);
        wrapper.orderByDesc(DistRescueService::getCreateTime);
        return page(page, wrapper).convert(this::toManageVO);
    }

    @Override
    public List<DistRescueService> listAll(String serviceName, String status) {
        LambdaQueryWrapper<DistRescueService> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DistRescueService::getDelFlag, "0");
        wrapper.like(StringUtils.isNotEmpty(serviceName), DistRescueService::getServiceName, serviceName);
        wrapper.eq(StringUtils.isNotEmpty(status), DistRescueService::getStatus, status);
        wrapper.orderByAsc(DistRescueService::getSortOrder);
        List<DistRescueService> services = list(wrapper);
        services.forEach(this::attachIconUrl);
        return services;
    }

    @Override
    public List<DistRescueServiceManageVO> listManageAll(String serviceName, String status) {
        return listAll(serviceName, status).stream().map(this::toManageVO).toList();
    }

    @Override
    public DistRescueServiceManageVO getManageInfo(Long id) {
        DistRescueService service = getOne(new LambdaQueryWrapper<DistRescueService>()
            .eq(DistRescueService::getId, id)
            .eq(DistRescueService::getDelFlag, "0"));
        if (service == null) {
            throw new ServiceException("救援服务不存在");
        }
        return toManageVO(service);
    }

    private DistRescueServiceManageVO toManageVO(DistRescueService service) {
        DistRescueServiceManageVO vo = new DistRescueServiceManageVO();
        BeanUtils.copyProperties(service, vo);
        vo.setIcon(buildIconUrl(service));
        return vo;
    }

    @Override
    public DistRescueService getByServiceName(String serviceName) {
        return getOne(new LambdaQueryWrapper<DistRescueService>()
                .eq(DistRescueService::getServiceName, serviceName)
                .eq(DistRescueService::getDelFlag, "0"));
    }

    @Override
    public void addService(DistRescueService entity) {
        normalizeIcon(entity);
        normalizeFixedFeeFields(entity);
        validateService(entity);
        checkNameUnique(entity);
        entity.setCreateBy(SecurityUtils.getUsername());
        entity.setDelFlag("0");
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
        if (entity.getId() == null) {
            throw new ServiceException("救援服务不存在");
        }
        getManageInfo(entity.getId());
        normalizeIcon(entity);
        normalizeFixedFeeFields(entity);
        validateService(entity);
        checkNameUnique(entity);
        entity.setUpdateBy(SecurityUtils.getUsername());
        validateRequiredSkillCodes(entity.getRequiredSkillCodes(), entity.getStatus());
        LambdaUpdateWrapper<DistRescueService> updateWrapper = new LambdaUpdateWrapper<DistRescueService>()
            .eq(DistRescueService::getId, entity.getId())
            .eq(DistRescueService::getDelFlag, "0")
            .set(DistRescueService::getIcon, entity.getIcon())
            .set(DistRescueService::getIconObjectKey, entity.getIconObjectKey());
        if (!update(entity, updateWrapper)) {
            throw new ServiceException("修改救援服务失败");
        }
    }

    private void normalizeIcon(DistRescueService entity) {
        String objectKey = entity.getIconObjectKey() == null ? null : entity.getIconObjectKey().trim();
        if (StringUtils.isNotEmpty(objectKey)) {
            entity.setIconObjectKey(objectKey);
            entity.setIcon(null);
            return;
        }

        String icon = entity.getIcon() == null ? null : entity.getIcon().trim();
        if (StringUtils.isEmpty(icon)) {
            entity.setIcon(null);
            entity.setIconObjectKey(null);
            return;
        }

        String publicPathPrefix = "/app/storage/public/";
        int publicPathIndex = icon.indexOf(publicPathPrefix);
        if (publicPathIndex >= 0) {
            objectKey = org.springframework.web.util.UriUtils.decode(
                icon.substring(publicPathIndex + publicPathPrefix.length()),
                java.nio.charset.StandardCharsets.UTF_8);
        } else if (icon.startsWith("http://") || icon.startsWith("https://")) {
            objectKey = objectStorageService.resolvePublicObjectKey(icon);
        } else if (icon.startsWith("/")) {
            throw new ServiceException("救援服务图标路径无法解析为对象键，请重新上传");
        } else {
            // tow.png、battery.png 等内置文件名仍保留在 icon 列，不转成对象键。
            entity.setIconObjectKey(null);
            return;
        }

        if (StringUtils.isEmpty(objectKey)) {
            throw new ServiceException("救援服务图标对象键不能为空");
        }
        entity.setIconObjectKey(objectKey);
        entity.setIcon(null);
    }

    private void attachIconUrl(DistRescueService service) {
        if (StringUtils.isNotEmpty(service.getIconObjectKey())) {
            service.setIcon(buildIconUrl(service));
        }
    }

    private String buildIconUrl(DistRescueService service) {
        if (StringUtils.isEmpty(service.getIconObjectKey())) {
            return service.getIcon();
        }
        try {
            return objectStorageService.buildPublicObjectUrl(service.getIconObjectKey());
        } catch (ServiceException exception) {
            // 图标回显失败时不影响救援服务目录和 App 服务项数据。
            return null;
        }
    }

    @Override
    public void removeService(Long[] ids) {
        for (Long id : ids) {
            DistRescueService entity = getOne(new LambdaQueryWrapper<DistRescueService>()
                .eq(DistRescueService::getId, id)
                .eq(DistRescueService::getDelFlag, "0"));
            if (entity == null) {
                throw new ServiceException("救援服务不存在或已删除");
            }
            entity.setDelFlag("1");
            entity.setUpdateBy(SecurityUtils.getUsername());
            if (!updateById(entity)) {
                throw new ServiceException("删除救援服务失败");
            }
        }
    }

    private void checkNameUnique(DistRescueService entity) {
        Long id = StringUtils.isNull(entity.getId()) ? -1L : entity.getId();
        DistRescueService exist = getOne(new LambdaQueryWrapper<DistRescueService>()
                .eq(DistRescueService::getServiceName, entity.getServiceName())
                .eq(DistRescueService::getDelFlag, "0")
                .ne(DistRescueService::getId, id));
        if (StringUtils.isNotNull(exist)) {
            throw new ServiceException("救援服务名称'" + entity.getServiceName() + "'已存在");
        }
    }

    private void validateService(DistRescueService service) {
        if (StringUtils.isBlank(service.getServiceName())) {
            throw new ServiceException("救援服务名称不能为空");
        }
        if (service.getStartPrice() == null || service.getStartPrice().compareTo(java.math.BigDecimal.ZERO) < 0) {
            throw new ServiceException("救援起步价不能为空且不能小于0");
        }
        if ((service.getStartCost() != null && service.getStartCost().compareTo(java.math.BigDecimal.ZERO) < 0)
            || (service.getUnitCost() != null && service.getUnitCost().compareTo(java.math.BigDecimal.ZERO) < 0)) {
            throw new ServiceException("救援直接成本不能小于0");
        }
        if (service.getSortOrder() != null && service.getSortOrder() < 0) {
            throw new ServiceException("显示排序不能小于0");
        }
        if (StringUtils.isNotEmpty(service.getStatus()) && !"0".equals(service.getStatus()) && !"1".equals(service.getStatus())) {
            throw new ServiceException("救援服务状态不合法");
        }
    }

    /** 当前道路救援按服务项固定收费，历史“每公里”字段保留为 0 以兼容既有表结构和订单快照。 */
    private void normalizeFixedFeeFields(DistRescueService service) {
        service.setUnitPrice(java.math.BigDecimal.ZERO);
        service.setUnitCost(java.math.BigDecimal.ZERO);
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
