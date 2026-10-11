package com.ruoyi.server.service.impl;

import static org.apache.commons.lang3.StringUtils.trimToNull;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.DistServiceTechnician;
import com.ruoyi.server.entity.domain.DistServiceTechnicianSkill;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.ServiceTechnicianApplyDTO;
import com.ruoyi.server.entity.dto.ServiceTechnicianAuditDTO;
import com.ruoyi.server.entity.dto.TechnicianLocationUpdateDTO;
import com.ruoyi.server.entity.dto.ServiceTechnicianOrderPageDTO;
import com.ruoyi.server.entity.dto.ServiceTechnicianSkillApplyDTO;
import com.ruoyi.server.entity.vo.ServiceTechnicianSkillOptionVO;
import com.ruoyi.server.entity.vo.ServiceTechnicianApplicationTypeVO;
import com.ruoyi.server.entity.vo.DistServiceTechnicianManageVO;
import com.ruoyi.server.entity.vo.DistServiceTechnicianSkillVO;
import com.ruoyi.server.entity.vo.DistServiceTechnicianSkillSummaryVO;
import com.ruoyi.server.entity.vo.DistServiceTechnicianDetailVO;
import com.ruoyi.server.entity.vo.ServiceTechnicianPerformanceVO;
import com.ruoyi.server.entity.vo.ServiceTechnicianOrderVO;
import com.ruoyi.server.enums.ServiceTechnicianSkill;
import com.ruoyi.server.mapper.DistServiceTechnicianMapper;
import com.ruoyi.server.mapper.DistServiceTechnicianSkillMapper;
import com.ruoyi.server.mapper.DistRescueOrderMapper;
import com.ruoyi.server.service.IDistServiceTechnicianService;
import com.ruoyi.server.service.ServiceTechnicianRatingService;
import com.ruoyi.server.enums.RescueOrderStatus;
import com.ruoyi.server.entity.domain.DistRescueOrder;
import com.ruoyi.server.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.BeanUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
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
    public static final String TYPE_ACCESSORY = "ACCESSORY";
    private static final String AUDIT_PENDING = "PENDING";
    private static final String AUDIT_APPROVED = "APPROVED";
    private static final String AUDIT_REJECTED = "REJECTED";
    private static final String STATUS_AVAILABLE = "AVAILABLE";

    private final IDistUserService distUserService;
    private final DistServiceTechnicianSkillMapper technicianSkillMapper;
    private final DistRescueOrderMapper distRescueOrderMapper;
    private final ServiceTechnicianRatingService technicianRatingService;

    @Override
    public IPage<DistServiceTechnicianManageVO> listManagePage(Integer pageNum, Integer pageSize,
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
        return result.convert(this::toManageVO);
    }

    @Override
    public DistServiceTechnicianDetailVO getManageDetail(Long id) {
        DistServiceTechnician technician = attachSkills(getRequired(id));
        DistServiceTechnicianDetailVO vo = new DistServiceTechnicianDetailVO();
        BeanUtils.copyProperties(technician, vo, "skills");
        ServiceTechnicianPerformanceVO performance = baseMapper.selectLivePerformance(technician.getId());
        if (performance != null) {
            vo.setServiceCount(performance.getServiceCount());
            vo.setRating(performance.getRating());
            vo.setRescueCount(performance.getRescueCount());
            vo.setMaintenanceCount(performance.getMaintenanceCount());
        }
        vo.setReviewCount(performance == null ? 0 : Math.max(performance.getReviewCount() == null ? 0 : performance.getReviewCount(), 0));
        vo.setLatestRatingAdjustment(technicianRatingService.getLatestRatingLog(technician.getId()));
        vo.setSkills(technician.getSkills().stream().map(skill -> {
            DistServiceTechnicianSkillVO skillVO = new DistServiceTechnicianSkillVO();
            BeanUtils.copyProperties(skill, skillVO);
            return skillVO;
        }).toList());
        return vo;
    }

    @Override
    public IPage<ServiceTechnicianOrderVO> listManageOrders(Long technicianId, ServiceTechnicianOrderPageDTO query) {
        getRequired(technicianId);
        ServiceTechnicianOrderPageDTO effectiveQuery = query == null ? new ServiceTechnicianOrderPageDTO() : query;
        String orderType = trimToNull(effectiveQuery.getOrderType());
        if (orderType != null && !TYPE_MAINTENANCE.equals(orderType) && !TYPE_RESCUE.equals(orderType)
            && !TYPE_ACCESSORY.equals(orderType)) {
            throw new ServiceException("订单类型仅支持 MAINTENANCE、RESCUE 或 ACCESSORY");
        }
        String reviewStatus = trimToNull(effectiveQuery.getReviewStatus());
        if (reviewStatus != null && !"ALL".equals(reviewStatus) && !"REVIEWED".equals(reviewStatus)
            && !"UNREVIEWED".equals(reviewStatus)) {
            throw new ServiceException("评价状态不合法");
        }
        return baseMapper.selectTechnicianOrderPage(
            new Page<>(PageUtils.normalizePageNum(effectiveQuery.getPageNum()),
                PageUtils.normalizePageSize(effectiveQuery.getPageSize(), 10, 100)),
            technicianId, orderType, trimToNull(effectiveQuery.getOrderStatus()),
            "ALL".equals(reviewStatus) ? null : reviewStatus, effectiveQuery.getScore());
    }

    private DistServiceTechnicianManageVO toManageVO(DistServiceTechnician technician) {
        DistServiceTechnicianManageVO vo = new DistServiceTechnicianManageVO();
        BeanUtils.copyProperties(technician, vo, "skills");
        ServiceTechnicianPerformanceVO performance = baseMapper.selectLivePerformance(technician.getId());
        if (performance != null) {
            vo.setServiceCount(performance.getServiceCount());
            vo.setRating(performance.getRating());
            vo.setRescueCount(performance.getRescueCount());
            vo.setMaintenanceCount(performance.getMaintenanceCount());
        }
        vo.setReviewCount(performance == null ? 0 : Math.max(performance.getReviewCount() == null ? 0 : performance.getReviewCount(), 0));
        if (technician.getSkills() != null) {
            vo.setSkills(technician.getSkills().stream().map(skill -> {
                DistServiceTechnicianSkillSummaryVO skillVO = new DistServiceTechnicianSkillSummaryVO();
                BeanUtils.copyProperties(skill, skillVO);
                return skillVO;
            }).toList());
        }
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DistServiceTechnician apply(Long userId, ServiceTechnicianApplyDTO dto) {
        DistUser user = requireUser(userId);
        List<ServiceTechnicianSkillApplyDTO> requestedSkills = normalizeSkills(dto.getSkills());
        DistServiceTechnician technician = getMyProfile(userId);
        if (technician == null) {
            // 历史技师没有登录账号；同手机号注册并申请时，将旧档案绑定到新账号，保留评分和服务统计。
            // 历史档案不得仅凭手机号自动认领，避免号码回收或历史重复数据造成错绑。
            technician = new DistServiceTechnician().setUserId(userId).setRating(BigDecimal.ZERO)
                .setServiceCount(0).setRescueCount(0).setMaintenanceCount(0).setDelFlag("0");
        }
        boolean firstApplication = technician.getId() == null;
        if (!firstApplication && requestedSkills.isEmpty()) {
            throw new ServiceException("请至少选择一项需要新增或重新申报的技能");
        }
        List<DistServiceTechnicianSkill> existingSkills = technician.getId() == null
            ? Collections.emptyList() : listSkills(technician.getId());
        boolean hasApprovedServiceDomainSkill = existingSkills.stream()
            .anyMatch(skill -> AUDIT_APPROVED.equals(skill.getAuditStatus())
                && (TYPE_MAINTENANCE.equals(requireSkill(skill.getSkillCode()).getServiceDomain())
                || TYPE_RESCUE.equals(requireSkill(skill.getSkillCode()).getServiceDomain())));
        Map<String, DistServiceTechnicianSkill> existingByCode = existingSkills.stream()
            .collect(Collectors.toMap(DistServiceTechnicianSkill::getSkillCode, Function.identity()));
        List<DistServiceTechnicianSkill> skillsToSave = new ArrayList<>();
        for (ServiceTechnicianSkillApplyDTO requested : requestedSkills) {
            ServiceTechnicianSkill definition = requireSkill(requested.getSkillCode());
            // 专项能力只能在已经具备基础服务资质后补充，不能单独形成可接单的技师档案。
            if ("SPECIAL".equals(definition.getServiceDomain()) && !hasApprovedServiceDomainSkill) {
                throw new ServiceException("专项能力须在已有审核通过的道路救援或上门维保技能后申请");
            }
            DistServiceTechnicianSkill existing = existingByCode.get(definition.name());
            if (existing != null && AUDIT_APPROVED.equals(existing.getAuditStatus())) {
                throw new ServiceException("技能“" + definition.getSkillName() + "”已审核通过，无需重复申报");
            }
            // 待审核记录中的证明材料已经进入后台审核队列。再次提交若直接复用该记录，
            // 会让技师在审核期间替换材料，导致审核人员看到的内容与提交时不一致。
            // 只有被驳回的技能才允许补充材料后重新申请。
            if (existing != null && AUDIT_PENDING.equals(existing.getAuditStatus())) {
                throw new ServiceException("技能“" + definition.getSkillName() + "”正在审核中，请等待审核结果后再操作");
            }
            DistServiceTechnicianSkill skill = existing == null ? new DistServiceTechnicianSkill()
                .setSkillCode(definition.name()).setSkillName(definition.getSkillName()).setDelFlag("0") : existing;
            skill.setSkillName(definition.getSkillName()).setCertificateUrls(requested.getCertificateUrls().trim())
                // 待审核或被驳回的技能不能参与接单匹配；审核通过时再由审核流程显式恢复为可接单，
                // 避免历史的暂停状态在重新申报后被错误继承。
                .setAuditStatus(AUDIT_PENDING).setAuditRemark(null).setAuditTime(null).setServiceStatus("RESTING").setDelFlag("0");
            skillsToSave.add(skill);
        }
        if (firstApplication && skillsToSave.isEmpty()) {
            throw new ServiceException("首次申请必须至少提交一项技能及证明材料");
        }

        // 已通过的技师补充技能属于单项技能申请，不能用空值或新文本覆盖已经审核生效的档案说明。
        // 首次申请及整体驳回后的补正仍需填写说明，且允许据此更新主档案。
        boolean preserveExistingSkillSummary = !firstApplication && AUDIT_APPROVED.equals(technician.getAuditStatus());
        String skillSummary = trimToNull(dto.getSkillSummary());
        if (!preserveExistingSkillSummary && skillSummary == null) {
            throw new ServiceException("技能说明不能为空");
        }
        technician.setUserId(userId).setName(resolveName(user)).setPhone(user.getPhone()).setAvatar(user.getAvatar())
            .setWorkYears(dto.getWorkYears()).setServiceArea(dto.getServiceArea().trim());
        if (!preserveExistingSkillSummary) {
            technician.setSkillSummary(skillSummary);
        }
        // service_types 是技师主表的必填兼容字段，不能等技能明细入库后再回写；
        // 首次申请时直接根据本次申请的技能生成，历史档案缺失该值时也同步补齐。
        if (firstApplication || trimToNull(technician.getServiceTypes()) == null) {
            technician.setServiceTypes(resolveServiceTypes(skillsToSave));
        }
        if (firstApplication || !AUDIT_APPROVED.equals(technician.getAuditStatus())) {
            technician.setAuditStatus(AUDIT_PENDING).setAuditRemark(null).setServiceStatus("RESTING");
        }
        if (technician.getId() == null ? !save(technician) : !updateById(technician)) {
            throw new ServiceException("提交技师申请失败");
        }
        for (DistServiceTechnicianSkill skill : skillsToSave) {
            skill.setTechnicianId(technician.getId());
            if (skill.getId() == null ? technicianSkillMapper.insert(skill) != 1
                : technicianSkillMapper.update(null, new LambdaUpdateWrapper<DistServiceTechnicianSkill>()
                    .eq(DistServiceTechnicianSkill::getId, skill.getId())
                    .eq(DistServiceTechnicianSkill::getTechnicianId, technician.getId())
                    .eq(DistServiceTechnicianSkill::getDelFlag, "0")
                    // 重新申请只能从已驳回状态流转到待审核。该条件同时防止并发请求
                    // 覆盖审核中的材料或把刚通过审核的技能回写为 PENDING。
                    .eq(DistServiceTechnicianSkill::getAuditStatus, AUDIT_REJECTED)
                    .set(DistServiceTechnicianSkill::getSkillName, skill.getSkillName())
                    .set(DistServiceTechnicianSkill::getCertificateUrls, skill.getCertificateUrls())
                    .set(DistServiceTechnicianSkill::getAuditStatus, skill.getAuditStatus())
                    .set(DistServiceTechnicianSkill::getAuditRemark, skill.getAuditRemark())
                    .set(DistServiceTechnicianSkill::getAuditTime, skill.getAuditTime())
                    .set(DistServiceTechnicianSkill::getDelFlag, skill.getDelFlag())) != 1) {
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
        if (technician == null) {
            return null;
        }
        technician = attachSkills(technician);
        // 档案计数由 Outbox/MQ 异步维护，但个人首页必须立即反映已完成订单事实，
        // 因此这里覆盖为与订单详情相同的实时聚合值。
        ServiceTechnicianPerformanceVO performance = baseMapper.selectLivePerformance(technician.getId());
        if (performance != null) {
            technician.setServiceCount(performance.getServiceCount())
                .setRescueCount(performance.getRescueCount())
                .setMaintenanceCount(performance.getMaintenanceCount())
                .setRating(performance.getRating());
        }
        return technician;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void audit(ServiceTechnicianAuditDTO dto) {
        // 技能审核会直接改变派单资格，必须先锁定技师主档案。正式派单和技能暂停也使用
        // 同一行锁，确保派单锁内看到的审核、接单状态和技能集合在订单写入前不会被并发撤销。
        DistServiceTechnician technician = baseMapper.selectForAssignmentUpdate(dto.getTechnicianId());
        if (technician == null) {
            throw new ServiceException("技师不存在");
        }
        if (technician.getUserId() == null) {
            throw new ServiceException("该历史技师尚未关联 App 账号，不能审核接单资格");
        }
        String result = normalizeAuditStatus(dto.getAuditStatus());
        String auditRemark = trimToNull(dto.getAuditRemark());
        if (AUDIT_REJECTED.equals(result) && auditRemark == null) {
            throw new ServiceException("驳回技能时必须填写审核意见");
        }
        if (technicianSkillMapper.update(null, new LambdaUpdateWrapper<DistServiceTechnicianSkill>()
            .eq(DistServiceTechnicianSkill::getId, dto.getSkillId())
            .eq(DistServiceTechnicianSkill::getTechnicianId, technician.getId())
            .eq(DistServiceTechnicianSkill::getDelFlag, "0")
            .eq(DistServiceTechnicianSkill::getAuditStatus, AUDIT_PENDING)
            .set(DistServiceTechnicianSkill::getAuditStatus, result)
            .set(DistServiceTechnicianSkill::getAuditRemark, auditRemark)
            .set(DistServiceTechnicianSkill::getAuditTime, LocalDateTime.now())
            // 单项技能审核通过后默认开放该技能接单；驳回时明确保持暂停，防止状态字段与审核结论冲突。
            .set(DistServiceTechnicianSkill::getServiceStatus,
                AUDIT_APPROVED.equals(result) ? STATUS_AVAILABLE : "RESTING")) != 1) {
            throw new ServiceException("技师技能已被其他审核操作处理，请刷新后重试");
        }
        refreshTechnicianAuditState(technician, auditRemark);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSkillServiceStatus(Long technicianId, Long skillId, String serviceStatus) {
        // 技能暂停与正式派单共用技师主表行锁。若派单已经进入锁内资格复核，暂停操作会等待
        // 本次派单提交；若暂停先取得锁，派单读取到的就是最新技能状态，不会把新订单派给已暂停技能。
        DistServiceTechnician technician = baseMapper.selectForAssignmentUpdate(technicianId);
        if (technician == null) {
            throw new ServiceException("技师不存在");
        }
        if (!AUDIT_APPROVED.equals(technician.getAuditStatus())) {
            throw new ServiceException("仅审核通过的技师可以调整技能接单状态");
        }
        String status = normalizeCode(serviceStatus);
        if (!STATUS_AVAILABLE.equals(status) && !"RESTING".equals(status)) {
            throw new ServiceException("技能接单状态仅支持 AVAILABLE 或 RESTING");
        }
        // 管理端只修改指定技能的候选、派单和抢单资格，不撤销既有订单，也不影响同档案下的其他技能。
        if (technicianSkillMapper.update(null, new LambdaUpdateWrapper<DistServiceTechnicianSkill>()
            .eq(DistServiceTechnicianSkill::getId, skillId)
            .eq(DistServiceTechnicianSkill::getTechnicianId, technician.getId())
            .eq(DistServiceTechnicianSkill::getDelFlag, "0")
            .eq(DistServiceTechnicianSkill::getAuditStatus, AUDIT_APPROVED)
            .set(DistServiceTechnicianSkill::getServiceStatus, status)) != 1) {
            throw new ServiceException("技能不存在、未审核通过或不属于当前技师");
        }
    }

    @Override
    public void updateProfile(Long technicianId, String serviceArea, Integer workYears) {
        DistServiceTechnician technician = getRequired(technicianId);
        String normalizedServiceArea = trimToNull(serviceArea);
        if (normalizedServiceArea == null || normalizedServiceArea.length() > 255) {
            throw new ServiceException("服务区域不能为空且不能超过255个字符");
        }
        if (workYears == null || workYears < 0 || workYears > 80) {
            throw new ServiceException("从业年限须为0到80之间的整数");
        }
        // 后台更正基础资料不影响已有审核结论、接单开关和按技能计算的派单资格。
        technician.setServiceArea(normalizedServiceArea).setWorkYears(workYears);
        if (!updateById(technician)) {
            throw new ServiceException("更新技师基础资料失败");
        }
    }

    @Override
    public List<DistServiceTechnician> listAssignable(String serviceType) {
        String type = normalizeType(serviceType);
        List<DistServiceTechnician> candidates = baseMapper.selectAssignableWithLivePerformance(type).stream()
            .filter(technician -> TYPE_ACCESSORY.equals(type) || hasApprovedSkillInDomain(technician.getId(), type))
            .collect(Collectors.toList());
        if (!TYPE_RESCUE.equals(type) || candidates.isEmpty()) {
            return candidates;
        }
        // 救援容量是候选资格的一部分。一次查询取得全部忙碌技师，避免候选弹窗和自动派单
        // 对每名技师单独统计；正式派单仍会锁技师行再次校验，处理查询后的并发变化。
        Set<Long> busyTechnicianIds = distRescueOrderMapper.selectList(new LambdaQueryWrapper<DistRescueOrder>()
                .select(DistRescueOrder::getTechnicianId)
                .eq(DistRescueOrder::getDelFlag, "0")
                .isNotNull(DistRescueOrder::getTechnicianId)
                .notIn(DistRescueOrder::getOrderStatus,
                    RescueOrderStatus.COMPLETED.getCode(), RescueOrderStatus.CANCELLED.getCode()))
            .stream().map(DistRescueOrder::getTechnicianId).collect(Collectors.toSet());
        return candidates.stream()
            .filter(technician -> !busyTechnicianIds.contains(technician.getId()))
            .collect(Collectors.toList());
    }

    @Override
    public DistServiceTechnician requireAssignable(Long technicianId, String serviceType) {
        return requireAssignable(technicianId, serviceType, Collections.emptySet());
    }

    @Override
    public DistServiceTechnician requireAssignable(Long technicianId, String serviceType, Collection<String> requiredSkillCodes) {
        return validateAssignable(getRequired(technicianId), serviceType, requiredSkillCodes);
    }

    @Override
    public DistServiceTechnician requireAssignableForUpdate(Long technicianId, String serviceType,
                                                            Collection<String> requiredSkillCodes) {
        DistServiceTechnician technician = baseMapper.selectForAssignmentUpdate(technicianId);
        if (technician == null) {
            throw new ServiceException("技师不存在");
        }
        return validateAssignable(technician, serviceType, requiredSkillCodes);
    }

    private DistServiceTechnician validateAssignable(DistServiceTechnician technician, String serviceType,
                                                      Collection<String> requiredSkillCodes) {
        String type = normalizeType(serviceType);
        if (technician.getUserId() == null || !AUDIT_APPROVED.equals(technician.getAuditStatus())
            || !STATUS_AVAILABLE.equals(technician.getServiceStatus())
            || (!TYPE_ACCESSORY.equals(type) && !containsType(technician.getServiceTypes(), type))
            || (!requiredSkillCodes.isEmpty() && !hasApprovedSkills(technician.getId(), requiredSkillCodes))) {
            throw new ServiceException("该技师当前不具备此类服务的接单资格");
        }
        return attachSkills(technician);
    }

    @Override
    public boolean isOrderTypeAssignable(Long technicianId, String orderType) {
        if (technicianId == null) {
            return false;
        }
        String type = normalizeType(orderType);
        DistServiceTechnician technician = getById(technicianId);
        return technician != null && "0".equals(technician.getDelFlag())
            && AUDIT_APPROVED.equals(technician.getAuditStatus())
            && STATUS_AVAILABLE.equals(technician.getServiceStatus())
            && (TYPE_ACCESSORY.equals(type) || containsType(technician.getServiceTypes(), type))
            && (TYPE_ACCESSORY.equals(type) || hasApprovedSkillInDomain(technician.getId(), type));
    }

    @Override
    public void requireOrderTypeAssignable(Long technicianId, String orderType) {
        if (!isOrderTypeAssignable(technicianId, orderType)) {
            throw new ServiceException("该技师当前不具备此类服务的接单资格");
        }
    }

    @Override
    public boolean hasApprovedSkills(Long technicianId, Collection<String> requiredSkillCodes) {
        if (requiredSkillCodes == null || requiredSkillCodes.isEmpty()) {
            return true;
        }
        Set<String> expected = requiredSkillCodes.stream().map(this::normalizeSkillCode).collect(Collectors.toSet());
        Set<String> approved = listSkills(technicianId).stream()
            .filter(skill -> AUDIT_APPROVED.equals(skill.getAuditStatus()) && STATUS_AVAILABLE.equals(skill.getServiceStatus()))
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
    public ServiceTechnicianPerformanceVO getLivePerformance(Long technicianId) {
        if (technicianId == null) {
            return null;
        }
        return baseMapper.selectLivePerformance(technicianId);
    }

    @Override
    public void updateCurrentLocation(Long userId, TechnicianLocationUpdateDTO dto) {
        // 0,0 是设备定位失败或客户端默认值，落库后会把救援路线错误拉到几内亚湾，必须在入口拒绝。
        if (BigDecimal.ZERO.compareTo(dto.getLongitude()) == 0 && BigDecimal.ZERO.compareTo(dto.getLatitude()) == 0) {
            throw new ServiceException("定位坐标无效，请确认已开启定位服务后重试");
        }
        DistServiceTechnician technician = requireApprovedByUserId(userId);
        long activeRescueOrderCount = distRescueOrderMapper.selectCount(new LambdaQueryWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getTechnicianId, technician.getId())
            .eq(DistRescueOrder::getDelFlag, "0")
            .in(DistRescueOrder::getOrderStatus,
                RescueOrderStatus.ON_THE_WAY.getCode(), RescueOrderStatus.RESCUING.getCode()));
        if (activeRescueOrderCount == 0) {
            throw new ServiceException("仅可在处理中的道路救援订单期间上报位置");
        }
        LocalDateTime now = LocalDateTime.now();
        // The App reports every 30 seconds. Reject tighter repeats server-side so a modified client
        // cannot turn the location endpoint into an unbounded database write path.
        LocalDateTime earliestAcceptedUpdateTime = now.minusSeconds(20);
        if (!update(new LambdaUpdateWrapper<DistServiceTechnician>()
            .eq(DistServiceTechnician::getId, technician.getId())
            .eq(DistServiceTechnician::getDelFlag, "0")
            .and(wrapper -> wrapper.isNull(DistServiceTechnician::getLocationUpdateTime)
                .or().le(DistServiceTechnician::getLocationUpdateTime, earliestAcceptedUpdateTime))
            .set(DistServiceTechnician::getCurrentLongitude, dto.getLongitude())
            .set(DistServiceTechnician::getCurrentLatitude, dto.getLatitude())
            .set(DistServiceTechnician::getLocationUpdateTime, now))) {
            throw new ServiceException("位置上报过于频繁或技师状态已变更，请稍后重试");
        }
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

    @Override
    public List<ServiceTechnicianApplicationTypeVO> listApplicationTypes() {
        Map<String, List<ServiceTechnicianSkill>> groups = new LinkedHashMap<>();
        for (ServiceTechnicianSkill skill : ServiceTechnicianSkill.values()) {
            groups.computeIfAbsent(skill.getApplicationTypeCode(), ignored -> new ArrayList<>()).add(skill);
        }
        return groups.values().stream().map(skills -> {
            ServiceTechnicianSkill firstSkill = skills.get(0);
            ServiceTechnicianApplicationTypeVO type = new ServiceTechnicianApplicationTypeVO();
            type.setCode(firstSkill.getApplicationTypeCode());
            type.setTypeName(firstSkill.getApplicationTypeName());
            type.setServiceDomain(firstSkill.getServiceDomain());
            type.setSkillCodes(skills.stream().map(Enum::name).toList());
            return type;
        }).toList();
    }

    private DistServiceTechnician getRequired(Long id) { DistServiceTechnician value = getById(id); if (value == null || !"0".equals(value.getDelFlag())) throw new ServiceException("技师档案不存在"); return value; }
    private DistServiceTechnician attachSkills(DistServiceTechnician technician) { technician.setSkills(listSkills(technician.getId())); return technician; }
    private void fillSkills(List<DistServiceTechnician> technicians) { technicians.forEach(this::attachSkills); }
    private List<DistServiceTechnicianSkill> listSkills(Long technicianId) { return technicianId == null ? Collections.emptyList() : technicianSkillMapper.selectList(new LambdaQueryWrapper<DistServiceTechnicianSkill>().eq(DistServiceTechnicianSkill::getTechnicianId, technicianId).eq(DistServiceTechnicianSkill::getDelFlag, "0").orderByAsc(DistServiceTechnicianSkill::getId)); }
    /**
     * 单项技能审核后，主档案只保存聚合状态：任一技能通过即可维持技师接单资格；
     * 没有通过项但仍存在待审技能时保持待审；全部技能均被驳回时才标记为驳回。
     */
    private void refreshTechnicianAuditState(DistServiceTechnician technician, String currentAuditRemark) {
        List<DistServiceTechnicianSkill> skills = listSkills(technician.getId());
        boolean hasApproved = skills.stream().anyMatch(skill -> AUDIT_APPROVED.equals(skill.getAuditStatus()));
        boolean hasPending = skills.stream().anyMatch(skill -> AUDIT_PENDING.equals(skill.getAuditStatus()));
        String auditStatus = hasApproved ? AUDIT_APPROVED : (hasPending ? AUDIT_PENDING : AUDIT_REJECTED);
        String serviceStatus = hasApproved
            ? (AUDIT_APPROVED.equals(technician.getAuditStatus()) ? technician.getServiceStatus() : STATUS_AVAILABLE)
            : "RESTING";
        String auditRemark = AUDIT_REJECTED.equals(auditStatus) ? currentAuditRemark : null;
        if (!update(new LambdaUpdateWrapper<DistServiceTechnician>()
            .eq(DistServiceTechnician::getId, technician.getId())
            .set(DistServiceTechnician::getAuditStatus, auditStatus)
            .set(DistServiceTechnician::getAuditRemark, auditRemark)
            .set(DistServiceTechnician::getServiceStatus, serviceStatus))) {
            throw new ServiceException("更新技师档案审核状态失败");
        }
    }
    private List<ServiceTechnicianSkillApplyDTO> normalizeSkills(List<ServiceTechnicianSkillApplyDTO> skills) { if (skills == null) return Collections.emptyList(); Set<String> codes = new LinkedHashSet<>(); List<ServiceTechnicianSkillApplyDTO> result = new ArrayList<>(); for (ServiceTechnicianSkillApplyDTO skill : skills) { if (skill == null || trimToNull(skill.getCertificateUrls()) == null) throw new ServiceException("每项技能均需上传证明材料"); String code = normalizeSkillCode(skill.getSkillCode()); if (!codes.add(code)) throw new ServiceException("技能不能重复选择"); skill.setSkillCode(code); result.add(skill); } return result; }
    private ServiceTechnicianSkill requireSkill(String code) { ServiceTechnicianSkill skill = ServiceTechnicianSkill.fromCode(code); if (skill == null) throw new ServiceException("不支持的技师技能编码"); return skill; }
    private String normalizeSkillCode(String code) { return requireSkill(code).name(); }
    private String resolveServiceTypes(List<DistServiceTechnicianSkill> skills) { return skills.stream().map(skill -> ServiceTechnicianSkill.fromCode(skill.getSkillCode())).filter(java.util.Objects::nonNull).map(ServiceTechnicianSkill::getServiceDomain).filter(domain -> TYPE_MAINTENANCE.equals(domain) || TYPE_RESCUE.equals(domain)).distinct().collect(Collectors.joining(",")); }
    private boolean hasApprovedSkillInDomain(Long technicianId, String domain) {
        return listSkills(technicianId).stream().anyMatch(skill -> AUDIT_APPROVED.equals(skill.getAuditStatus())
            && STATUS_AVAILABLE.equals(skill.getServiceStatus()) && domain.equals(requireSkill(skill.getSkillCode()).getServiceDomain()));
    }
    private DistUser requireUser(Long userId) { DistUser user = distUserService.getById(userId); if (user == null || Boolean.TRUE.equals(user.getStatus())) throw new ServiceException("当前登录账号不可用"); return user; }
    private String resolveName(DistUser user) { return StringUtils.isNotEmpty(user.getRealName()) ? user.getRealName() : user.getUsername(); }
    private String normalizeType(String value) { String type = normalizeCode(value); if (!TYPE_MAINTENANCE.equals(type) && !TYPE_RESCUE.equals(type) && !TYPE_ACCESSORY.equals(type)) throw new ServiceException("服务类型仅支持 MAINTENANCE、RESCUE 或 ACCESSORY"); return type; }
    private String normalizeAuditStatus(String value) { String status = normalizeCode(value); if (!AUDIT_APPROVED.equals(status) && !AUDIT_REJECTED.equals(status)) throw new ServiceException("审核结果仅支持 APPROVED 或 REJECTED"); return status; }
    private boolean containsType(String types, String expected) { return types != null && java.util.Arrays.asList(types.split(",")).contains(expected); }
    private String normalizeCode(String value) { String normalized = trimToNull(value); return normalized == null ? null : normalized.toUpperCase(java.util.Locale.ROOT); }
}
