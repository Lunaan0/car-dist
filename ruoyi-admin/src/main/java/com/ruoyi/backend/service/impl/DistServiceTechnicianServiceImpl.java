package com.ruoyi.backend.service.impl;

import static org.apache.commons.lang3.StringUtils.trimToNull;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.domain.DistServiceTechnicianSkill;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.ServiceTechnicianApplyDTO;
import com.ruoyi.backend.entity.dto.ServiceTechnicianAuditDTO;
import com.ruoyi.backend.entity.dto.ServiceTechnicianSkillApplyDTO;
import com.ruoyi.backend.entity.vo.ServiceTechnicianSkillOptionVO;
import com.ruoyi.backend.enums.ServiceTechnicianSkill;
import com.ruoyi.backend.mapper.DistServiceTechnicianMapper;
import com.ruoyi.backend.mapper.DistServiceTechnicianSkillMapper;
import com.ruoyi.backend.service.IDistServiceTechnicianService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DistServiceTechnicianServiceImpl extends ServiceImpl<DistServiceTechnicianMapper, DistServiceTechnician>
    implements IDistServiceTechnicianService {
    public static final String TYPE_MAINTENANCE = "MAINTENANCE";
    public static final String TYPE_RESCUE = "RESCUE";
    private static final String AUDIT_PENDING = "PENDING";
    private static final String AUDIT_APPROVED = "APPROVED";
    private static final String AUDIT_REJECTED = "REJECTED";
    private static final String STATUS_AVAILABLE = "AVAILABLE";

    private final IDistUserService distUserService;
    private final DistServiceTechnicianSkillMapper technicianSkillMapper;

    @Override
    public IPage<DistServiceTechnician> listManagePage(Integer pageNum, Integer pageSize,
                                                       String auditStatus, String keyword) {
        Page<DistServiceTechnician> page = new Page<>(PageUtils.normalizePageNum(pageNum),
            PageUtils.normalizePageSize(pageSize, 10, 100));
        String normalizedAuditStatus = trimToNull(auditStatus);
        String normalizedKeyword = trimToNull(keyword);
        IPage<DistServiceTechnician> result = page(page, new LambdaQueryWrapper<DistServiceTechnician>()
            .eq(DistServiceTechnician::getDelFlag, "0")
            .eq(normalizedAuditStatus != null, DistServiceTechnician::getAuditStatus, normalizedAuditStatus)
            .and(normalizedKeyword != null, wrapper -> wrapper
                .like(DistServiceTechnician::getName, normalizedKeyword)
                .or()
                .like(DistServiceTechnician::getPhone, normalizedKeyword))
            .orderByDesc(DistServiceTechnician::getId));
        fillSkills(result.getRecords());
        return result;
    }

    @Override
    public DistServiceTechnician getManageDetail(Long id) {
        return attachSkills(getRequired(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DistServiceTechnician apply(Long userId, ServiceTechnicianApplyDTO dto) {
        DistUser user = requireUser(userId);
        List<ServiceTechnicianSkillApplyDTO> requestedSkills = normalizeSkills(dto.getSkills());
        DistServiceTechnician technician = getMyProfile(userId);
        if (technician == null) {
            // 历史技师没有登录账号；同手机号注册并申请时，将旧档案绑定到新账号，保留评分和服务统计。
            technician = findUnboundLegacyProfile(user.getPhone());
        }
        if (technician == null) {
            technician = new DistServiceTechnician().setUserId(userId).setRating(BigDecimal.ZERO)
                .setServiceCount(0).setRescueCount(0).setMaintenanceCount(0).setDelFlag("0");
        }
        boolean firstApplication = technician.getId() == null;
        if (!firstApplication && requestedSkills.isEmpty()) {
            throw new ServiceException("请至少选择一项需要新增或重新申报的技能");
        }
        List<DistServiceTechnicianSkill> existingSkills = technician.getId() == null
            ? Collections.emptyList() : listSkills(technician.getId());
        Map<String, DistServiceTechnicianSkill> existingByCode = existingSkills.stream()
            .collect(Collectors.toMap(DistServiceTechnicianSkill::getSkillCode, Function.identity()));
        List<DistServiceTechnicianSkill> skillsToSave = new ArrayList<>();
        for (ServiceTechnicianSkillApplyDTO requested : requestedSkills) {
            ServiceTechnicianSkill definition = requireSkill(requested.getSkillCode());
            DistServiceTechnicianSkill existing = existingByCode.get(definition.name());
            if (existing != null && AUDIT_APPROVED.equals(existing.getAuditStatus())) {
                throw new ServiceException("技能“" + definition.getSkillName() + "”已审核通过，无需重复申报");
            }
            DistServiceTechnicianSkill skill = existing == null ? new DistServiceTechnicianSkill()
                .setSkillCode(definition.name()).setSkillName(definition.getSkillName()).setDelFlag("0") : existing;
            skill.setSkillName(definition.getSkillName()).setCertificateUrls(requested.getCertificateUrls().trim())
                .setAuditStatus(AUDIT_PENDING).setAuditRemark(null).setAuditTime(null).setDelFlag("0");
            skillsToSave.add(skill);
        }
        if (firstApplication && skillsToSave.isEmpty()) {
            throw new ServiceException("首次申请必须至少提交一项技能及证明材料");
        }

        // 首次申请或原申请被拒绝后重新提交，需要重新审核档案；已入驻人员补充技能时保留既有接单资格。
        technician.setUserId(userId).setName(resolveName(user)).setPhone(user.getPhone()).setAvatar(user.getAvatar())
            .setWorkYears(dto.getWorkYears()).setServiceArea(dto.getServiceArea().trim())
            .setSkillSummary(trimToNull(dto.getSkillSummary()));
        if (firstApplication || !AUDIT_APPROVED.equals(technician.getAuditStatus())) {
            technician.setAuditStatus(AUDIT_PENDING).setAuditRemark(null).setServiceStatus("RESTING");
        }
        if (technician.getId() == null ? !save(technician) : !updateById(technician)) {
            throw new ServiceException("提交技师申请失败");
        }
        for (DistServiceTechnicianSkill skill : skillsToSave) {
            skill.setTechnicianId(technician.getId());
            if (skill.getId() == null ? technicianSkillMapper.insert(skill) != 1 : technicianSkillMapper.updateById(skill) != 1) {
                throw new ServiceException("保存技师技能申请失败");
            }
        }
        // serviceTypes 仅保留服务域兼容旧查询，真实派单资格始终以单项技能审核结果为准。
        List<DistServiceTechnicianSkill> allSkills = listSkills(technician.getId());
        technician.setServiceTypes(resolveServiceTypes(allSkills));
        if (!updateById(technician)) {
            throw new ServiceException("更新技师服务范围失败");
        }
        technician.setSkills(allSkills);
        return technician;
    }

    @Override
    public DistServiceTechnician getMyProfile(Long userId) {
        if (userId == null) {
            return null;
        }
        DistServiceTechnician technician = getOne(new LambdaQueryWrapper<DistServiceTechnician>()
            .eq(DistServiceTechnician::getUserId, userId).eq(DistServiceTechnician::getDelFlag, "0").last("limit 1"));
        return technician == null ? null : attachSkills(technician);
    }

    @Override
    public void audit(ServiceTechnicianAuditDTO dto) {
        DistServiceTechnician technician = getRequired(dto.getTechnicianId());
        if (technician.getUserId() == null) {
            throw new ServiceException("该历史技师尚未关联 App 账号，不能审核接单资格");
        }
        String result = normalizeAuditStatus(dto.getAuditStatus());
        List<DistServiceTechnicianSkill> pendingSkills = listPendingSkills(technician.getId(), dto.getSkillIds());
        if (pendingSkills.isEmpty()) {
            throw new ServiceException("没有可审核的待审核技能");
        }
        boolean auditWholeApplication = dto.getSkillIds() == null || dto.getSkillIds().isEmpty();
        if (auditWholeApplication && !AUDIT_PENDING.equals(technician.getAuditStatus())) {
            throw new ServiceException("已入驻技师补充技能时请指定待审核技能");
        }
        for (DistServiceTechnicianSkill skill : pendingSkills) {
            if (technicianSkillMapper.update(null, new LambdaUpdateWrapper<DistServiceTechnicianSkill>()
                .eq(DistServiceTechnicianSkill::getId, skill.getId())
                .eq(DistServiceTechnicianSkill::getTechnicianId, technician.getId())
                .eq(DistServiceTechnicianSkill::getAuditStatus, AUDIT_PENDING)
                .set(DistServiceTechnicianSkill::getAuditStatus, result)
                .set(DistServiceTechnicianSkill::getAuditRemark, trimToNull(dto.getAuditRemark()))
                .set(DistServiceTechnicianSkill::getAuditTime, LocalDateTime.now())) != 1) {
                throw new ServiceException("技师技能已被其他审核操作处理，请刷新后重试");
            }
        }
        if (auditWholeApplication && !update(new LambdaUpdateWrapper<DistServiceTechnician>()
            .eq(DistServiceTechnician::getId, technician.getId())
            .eq(DistServiceTechnician::getAuditStatus, AUDIT_PENDING)
            .set(DistServiceTechnician::getAuditStatus, result)
            .set(DistServiceTechnician::getAuditRemark, trimToNull(dto.getAuditRemark()))
            .set(DistServiceTechnician::getServiceStatus, AUDIT_APPROVED.equals(result) ? STATUS_AVAILABLE : "RESTING"))) {
            throw new ServiceException("技师申请已被其他审核操作处理，请刷新后重试");
        }
    }

    @Override
    public void updateServiceStatus(Long technicianId, String serviceStatus) {
        DistServiceTechnician technician = getRequired(technicianId);
        if (!AUDIT_APPROVED.equals(technician.getAuditStatus())) throw new ServiceException("仅审核通过的技师可以调整接单状态");
        String status = normalizeCode(serviceStatus);
        if (!STATUS_AVAILABLE.equals(status) && !"RESTING".equals(status)) throw new ServiceException("接单状态仅支持 AVAILABLE 或 RESTING");
        technician.setServiceStatus(status);
        if (!updateById(technician)) throw new ServiceException("更新接单状态失败");
    }

    @Override
    public List<DistServiceTechnician> listAssignable(String serviceType) {
        String type = normalizeType(serviceType);
        return list(new LambdaQueryWrapper<DistServiceTechnician>().eq(DistServiceTechnician::getDelFlag, "0")
            .eq(DistServiceTechnician::getAuditStatus, AUDIT_APPROVED).eq(DistServiceTechnician::getServiceStatus, STATUS_AVAILABLE)
            .apply("FIND_IN_SET({0}, service_types)", type).orderByDesc(DistServiceTechnician::getRating)
            .orderByAsc(DistServiceTechnician::getServiceCount).orderByAsc(DistServiceTechnician::getId)).stream()
            .filter(technician -> hasApprovedSkillInDomain(technician.getId(), type)).collect(Collectors.toList());
    }

    @Override
    public DistServiceTechnician requireAssignable(Long technicianId, String serviceType) {
        return requireAssignable(technicianId, serviceType, Collections.emptySet());
    }

    @Override
    public DistServiceTechnician requireAssignable(Long technicianId, String serviceType, Collection<String> requiredSkillCodes) {
        DistServiceTechnician technician = getRequired(technicianId);
        if (!AUDIT_APPROVED.equals(technician.getAuditStatus()) || !STATUS_AVAILABLE.equals(technician.getServiceStatus())
            || !containsType(technician.getServiceTypes(), normalizeType(serviceType))
            || (!requiredSkillCodes.isEmpty() && !hasApprovedSkills(technicianId, requiredSkillCodes))) {
            throw new ServiceException("该技师当前不具备此类服务的接单资格");
        }
        return attachSkills(technician);
    }

    @Override
    public boolean hasApprovedSkills(Long technicianId, Collection<String> requiredSkillCodes) {
        if (requiredSkillCodes == null || requiredSkillCodes.isEmpty()) {
            return true;
        }
        Set<String> expected = requiredSkillCodes.stream().map(this::normalizeSkillCode).collect(Collectors.toSet());
        Set<String> approved = listSkills(technicianId).stream().filter(skill -> AUDIT_APPROVED.equals(skill.getAuditStatus()))
            .map(DistServiceTechnicianSkill::getSkillCode).collect(Collectors.toSet());
        return approved.containsAll(expected);
    }

    @Override
    public DistServiceTechnician requireApprovedByUserId(Long userId) {
        DistServiceTechnician technician = getMyProfile(userId);
        if (technician == null || !AUDIT_APPROVED.equals(technician.getAuditStatus())) throw new ServiceException("当前账号不是审核通过的服务技师");
        return technician;
    }

    @Override
    public List<ServiceTechnicianSkillOptionVO> listSkillOptions() {
        return EnumSet.allOf(ServiceTechnicianSkill.class).stream().map(skill -> {
            ServiceTechnicianSkillOptionVO option = new ServiceTechnicianSkillOptionVO();
            option.setSkillCode(skill.name());
            option.setSkillName(skill.getSkillName());
            option.setServiceDomain(skill.getServiceDomain());
            return option;
        }).collect(Collectors.toList());
    }

    private DistServiceTechnician getRequired(Long id) { DistServiceTechnician value = getById(id); if (value == null || !"0".equals(value.getDelFlag())) throw new ServiceException("技师档案不存在"); return value; }
    private DistServiceTechnician findUnboundLegacyProfile(String phone) {
        if (StringUtils.isEmpty(phone)) {
            return null;
        }
        return getOne(new LambdaQueryWrapper<DistServiceTechnician>()
            .isNull(DistServiceTechnician::getUserId).eq(DistServiceTechnician::getPhone, phone)
            .eq(DistServiceTechnician::getDelFlag, "0").last("limit 1"));
    }
    private DistServiceTechnician attachSkills(DistServiceTechnician technician) { technician.setSkills(listSkills(technician.getId())); return technician; }
    private void fillSkills(List<DistServiceTechnician> technicians) { technicians.forEach(this::attachSkills); }
    private List<DistServiceTechnicianSkill> listSkills(Long technicianId) { return technicianId == null ? Collections.emptyList() : technicianSkillMapper.selectList(new LambdaQueryWrapper<DistServiceTechnicianSkill>().eq(DistServiceTechnicianSkill::getTechnicianId, technicianId).eq(DistServiceTechnicianSkill::getDelFlag, "0").orderByAsc(DistServiceTechnicianSkill::getId)); }
    private List<DistServiceTechnicianSkill> listPendingSkills(Long technicianId, List<Long> skillIds) { return technicianSkillMapper.selectList(new LambdaQueryWrapper<DistServiceTechnicianSkill>().eq(DistServiceTechnicianSkill::getTechnicianId, technicianId).eq(DistServiceTechnicianSkill::getDelFlag, "0").eq(DistServiceTechnicianSkill::getAuditStatus, AUDIT_PENDING).in(skillIds != null && !skillIds.isEmpty(), DistServiceTechnicianSkill::getId, skillIds)); }
    private List<ServiceTechnicianSkillApplyDTO> normalizeSkills(List<ServiceTechnicianSkillApplyDTO> skills) { if (skills == null) return Collections.emptyList(); Set<String> codes = new LinkedHashSet<>(); List<ServiceTechnicianSkillApplyDTO> result = new ArrayList<>(); for (ServiceTechnicianSkillApplyDTO skill : skills) { if (skill == null || trimToNull(skill.getCertificateUrls()) == null) throw new ServiceException("每项技能均需上传证明材料"); String code = normalizeSkillCode(skill.getSkillCode()); if (!codes.add(code)) throw new ServiceException("技能不能重复选择"); skill.setSkillCode(code); result.add(skill); } return result; }
    private ServiceTechnicianSkill requireSkill(String code) { ServiceTechnicianSkill skill = ServiceTechnicianSkill.fromCode(code); if (skill == null) throw new ServiceException("不支持的技师技能编码"); return skill; }
    private String normalizeSkillCode(String code) { return requireSkill(code).name(); }
    private String resolveServiceTypes(List<DistServiceTechnicianSkill> skills) { return skills.stream().map(skill -> ServiceTechnicianSkill.fromCode(skill.getSkillCode())).filter(java.util.Objects::nonNull).map(ServiceTechnicianSkill::getServiceDomain).filter(domain -> TYPE_MAINTENANCE.equals(domain) || TYPE_RESCUE.equals(domain)).distinct().collect(Collectors.joining(",")); }
    private boolean hasApprovedSkillInDomain(Long technicianId, String domain) { return listSkills(technicianId).stream().anyMatch(skill -> AUDIT_APPROVED.equals(skill.getAuditStatus()) && domain.equals(requireSkill(skill.getSkillCode()).getServiceDomain())); }
    private DistUser requireUser(Long userId) { DistUser user = distUserService.getById(userId); if (user == null || Boolean.TRUE.equals(user.getStatus())) throw new ServiceException("当前登录账号不可用"); return user; }
    private String resolveName(DistUser user) { return StringUtils.isNotEmpty(user.getRealName()) ? user.getRealName() : user.getUsername(); }
    private String normalizeType(String value) { String type = normalizeCode(value); if (!TYPE_MAINTENANCE.equals(type) && !TYPE_RESCUE.equals(type)) throw new ServiceException("服务类型仅支持 MAINTENANCE 或 RESCUE"); return type; }
    private String normalizeAuditStatus(String value) { String status = normalizeCode(value); if (!AUDIT_APPROVED.equals(status) && !AUDIT_REJECTED.equals(status)) throw new ServiceException("审核结果仅支持 APPROVED 或 REJECTED"); return status; }
    private boolean containsType(String types, String expected) { return types != null && java.util.Arrays.asList(types.split(",")).contains(expected); }
    private String normalizeCode(String value) { String normalized = trimToNull(value); return normalized == null ? null : normalized.toUpperCase(java.util.Locale.ROOT); }
}
