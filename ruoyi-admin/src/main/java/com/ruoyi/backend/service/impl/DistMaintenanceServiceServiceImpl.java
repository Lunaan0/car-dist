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
import com.ruoyi.backend.entity.dto.DistMaintenanceServicePageDTO;
import com.ruoyi.backend.enums.ServiceTechnicianSkill;
import com.ruoyi.backend.mapper.DistMaintenanceServiceMapper;
import com.ruoyi.backend.service.IDistMaintenanceServiceService;
import org.springframework.stereotype.Service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class DistMaintenanceServiceServiceImpl extends ServiceImpl<DistMaintenanceServiceMapper, DistMaintenanceService> implements IDistMaintenanceServiceService {

    @Override
    public IPage<DistMaintenanceService> listPage(DistMaintenanceServicePageDTO pageDTO) {
        Integer pageNum = PageUtils.normalizePageNum(pageDTO.getPageNum());
        Integer pageSize = PageUtils.normalizePageSize(pageDTO.getPageSize(), 10, 100);
        Page<DistMaintenanceService> page = new Page<>(pageNum, pageSize);

        LambdaQueryWrapper<DistMaintenanceService> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(DistMaintenanceService::getDelFlag, "0");
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getServiceName()), DistMaintenanceService::getServiceName, pageDTO.getServiceName());
        queryWrapper.eq(StringUtils.isNotEmpty(pageDTO.getStatus()), DistMaintenanceService::getStatus, pageDTO.getStatus());
        queryWrapper.orderByAsc(DistMaintenanceService::getSortOrder);
        queryWrapper.orderByDesc(DistMaintenanceService::getCreateTime);
        return page(page, queryWrapper);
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
        // 车主只选择服务项；启用服务时由名称和说明自动归类为技师能力要求，不向 App 暴露技能选择。
        if ("0".equals(distMaintenanceService.getStatus())) {
            autoAssignRequiredSkillCodes(distMaintenanceService);
        }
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
        // 历史服务首次编辑或启用时同样补齐自动分类，避免旧数据继续阻断车主预约。
        if ("0".equals(distMaintenanceService.getStatus())) {
            autoAssignRequiredSkillCodes(distMaintenanceService);
        }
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
     * 根据运营创建的服务名称和说明生成技能要求。创建后的编码被冻结在服务项与订单中，
     * 因而车主下单不需要、也不能选择技术类别；名称无法安全识别时拒绝启用，避免错误派单。
     */
    private void autoAssignRequiredSkillCodes(DistMaintenanceService service) {
        if (StringUtils.isNotEmpty(service.getRequiredSkillCodes())) {
            return;
        }
        String source = (StringUtils.nvl(service.getServiceName(), "") + " " + StringUtils.nvl(service.getServiceDesc(), "")).toLowerCase();
        Set<String> codes = new LinkedHashSet<>();
        if (containsAny(source, "新能源", "高压", "充电系统")) {
            codes.add(ServiceTechnicianSkill.MAINTENANCE_DIAGNOSIS.name());
            codes.add(ServiceTechnicianSkill.SPECIAL_NEW_ENERGY_HIGH_VOLTAGE.name());
        } else if (containsAny(source, "轮胎", "补胎", "动平衡", "四轮定位")) {
            codes.add(ServiceTechnicianSkill.MAINTENANCE_TIRE.name());
        } else if (containsAny(source, "电瓶", "蓄电池", "搭电", "电气")) {
            codes.add(ServiceTechnicianSkill.MAINTENANCE_BATTERY.name());
        } else if (containsAny(source, "检修", "诊断", "检测", "故障", "排查")) {
            codes.add(ServiceTechnicianSkill.MAINTENANCE_DIAGNOSIS.name());
        } else if (containsAny(source, "保养", "机油", "机滤", "空滤", "空调滤")) {
            codes.add(ServiceTechnicianSkill.MAINTENANCE_BASIC.name());
        }
        if (codes.isEmpty()) {
            throw new ServiceException("无法根据服务名称自动识别技师能力，请使用保养、轮胎、电瓶、检修或新能源等明确业务名称");
        }
        service.setRequiredSkillCodes(String.join(",", codes));
    }

    private boolean containsAny(String source, String... keywords) {
        for (String keyword : keywords) {
            if (source.contains(keyword)) {
                return true;
            }
        }
        return false;
    }
}
