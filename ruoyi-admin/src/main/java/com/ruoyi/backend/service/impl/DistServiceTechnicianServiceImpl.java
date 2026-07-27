package com.ruoyi.backend.service.impl;

import static org.apache.commons.lang3.StringUtils.trimToNull;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.ServiceTechnicianApplyDTO;
import com.ruoyi.backend.entity.dto.ServiceTechnicianAuditDTO;
import com.ruoyi.backend.mapper.DistServiceTechnicianMapper;
import com.ruoyi.backend.service.IDistServiceTechnicianService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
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

    @Override
    public IPage<DistServiceTechnician> listManagePage(Integer pageNum, Integer pageSize,
                                                       String auditStatus, String keyword) {
        Page<DistServiceTechnician> page = new Page<>(PageUtils.normalizePageNum(pageNum),
            PageUtils.normalizePageSize(pageSize, 10, 100));
        String normalizedAuditStatus = trimToNull(auditStatus);
        String normalizedKeyword = trimToNull(keyword);
        return page(page, new LambdaQueryWrapper<DistServiceTechnician>()
            .eq(DistServiceTechnician::getDelFlag, "0")
            .eq(normalizedAuditStatus != null, DistServiceTechnician::getAuditStatus, normalizedAuditStatus)
            .and(normalizedKeyword != null, wrapper -> wrapper
                .like(DistServiceTechnician::getName, normalizedKeyword)
                .or()
                .like(DistServiceTechnician::getPhone, normalizedKeyword))
            .orderByDesc(DistServiceTechnician::getId));
    }

    @Override
    public DistServiceTechnician getManageDetail(Long id) {
        return getRequired(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DistServiceTechnician apply(Long userId, ServiceTechnicianApplyDTO dto) {
        DistUser user = requireUser(userId);
        String types = normalizeTypes(dto.getServiceTypes());
        DistServiceTechnician technician = getMyProfile(userId);
        if (technician == null) {
            // 历史技师没有登录账号；同手机号注册并申请时，将旧档案绑定到新账号，保留评分和服务统计。
            technician = findUnboundLegacyProfile(user.getPhone());
        }
        if (technician == null) {
            technician = new DistServiceTechnician().setUserId(userId).setRating(BigDecimal.ZERO)
                .setServiceCount(0).setRescueCount(0).setMaintenanceCount(0).setDelFlag("0");
        }
        // 每次资料变更都重新进入审核，避免审核通过后悄悄扩大服务范围或替换资质材料。
        technician.setUserId(userId).setName(resolveName(user)).setPhone(user.getPhone()).setAvatar(user.getAvatar())
            .setWorkYears(dto.getWorkYears()).setServiceTypes(types).setServiceArea(dto.getServiceArea().trim())
            .setSkillSummary(dto.getSkillSummary().trim()).setCertificateUrls(trimToNull(dto.getCertificateUrls()))
            .setAuditStatus(AUDIT_PENDING).setAuditRemark(null).setServiceStatus("RESTING");
        if (technician.getId() == null ? !save(technician) : !updateById(technician)) {
            throw new ServiceException("提交技师申请失败");
        }
        return technician;
    }

    @Override
    public DistServiceTechnician getMyProfile(Long userId) {
        return userId == null ? null : getOne(new LambdaQueryWrapper<DistServiceTechnician>()
            .eq(DistServiceTechnician::getUserId, userId).eq(DistServiceTechnician::getDelFlag, "0").last("limit 1"));
    }

    @Override
    public void audit(ServiceTechnicianAuditDTO dto) {
        DistServiceTechnician technician = getRequired(dto.getTechnicianId());
        if (technician.getUserId() == null) {
            throw new ServiceException("该历史技师尚未关联 App 账号，不能审核接单资格");
        }
        if (!AUDIT_PENDING.equals(technician.getAuditStatus())) {
            throw new ServiceException("该申请已处理；技师修改资料重新提交后才能再次审核");
        }
        String result = normalizeAuditStatus(dto.getAuditStatus());
        if (!update(new LambdaUpdateWrapper<DistServiceTechnician>()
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
            .orderByAsc(DistServiceTechnician::getServiceCount).orderByAsc(DistServiceTechnician::getId));
    }

    @Override
    public DistServiceTechnician requireAssignable(Long technicianId, String serviceType) {
        DistServiceTechnician technician = getRequired(technicianId);
        if (!AUDIT_APPROVED.equals(technician.getAuditStatus()) || !STATUS_AVAILABLE.equals(technician.getServiceStatus())
            || !containsType(technician.getServiceTypes(), normalizeType(serviceType))) {
            throw new ServiceException("该技师当前不具备此类服务的接单资格");
        }
        return technician;
    }

    @Override
    public DistServiceTechnician requireApprovedByUserId(Long userId) {
        DistServiceTechnician technician = getMyProfile(userId);
        if (technician == null || !AUDIT_APPROVED.equals(technician.getAuditStatus())) throw new ServiceException("当前账号不是审核通过的服务技师");
        return technician;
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
    private DistUser requireUser(Long userId) { DistUser user = distUserService.getById(userId); if (user == null || Boolean.TRUE.equals(user.getStatus())) throw new ServiceException("当前登录账号不可用"); return user; }
    private String resolveName(DistUser user) { return StringUtils.isNotEmpty(user.getRealName()) ? user.getRealName() : user.getUsername(); }
    private String normalizeTypes(List<String> source) { Set<String> values = source.stream().map(this::normalizeType).collect(Collectors.toCollection(LinkedHashSet::new)); return String.join(",", values); }
    private String normalizeType(String value) { String type = normalizeCode(value); if (!TYPE_MAINTENANCE.equals(type) && !TYPE_RESCUE.equals(type)) throw new ServiceException("服务类型仅支持 MAINTENANCE 或 RESCUE"); return type; }
    private String normalizeAuditStatus(String value) { String status = normalizeCode(value); if (!AUDIT_APPROVED.equals(status) && !AUDIT_REJECTED.equals(status)) throw new ServiceException("审核结果仅支持 APPROVED 或 REJECTED"); return status; }
    private boolean containsType(String types, String expected) { return types != null && java.util.Arrays.asList(types.split(",")).contains(expected); }
    private String normalizeCode(String value) { String normalized = trimToNull(value); return normalized == null ? null : normalized.toUpperCase(java.util.Locale.ROOT); }
}
