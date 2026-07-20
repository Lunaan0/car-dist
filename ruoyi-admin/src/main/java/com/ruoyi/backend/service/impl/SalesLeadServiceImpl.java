package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistSalesLead;
import com.ruoyi.backend.entity.domain.DistSalesLeadFollowLog;
import com.ruoyi.backend.entity.domain.DistSalesLeadPlan;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.SalesLeadCreateDTO;
import com.ruoyi.backend.entity.dto.SalesLeadInterestCreateDTO;
import com.ruoyi.backend.entity.dto.SalesLeadLedgerQueryDTO;
import com.ruoyi.backend.entity.dto.SalesLeadPlanCreateDTO;
import com.ruoyi.backend.entity.dto.SalesLeadPlanExecuteDTO;
import com.ruoyi.backend.entity.dto.SalesLeadQueryDTO;
import com.ruoyi.backend.entity.dto.SalesLeadStatusUpdateDTO;
import com.ruoyi.backend.entity.vo.SalesLeadDetailVO;
import com.ruoyi.backend.entity.vo.SalesLeadLedgerVO;
import com.ruoyi.backend.entity.vo.SalesLeadListVO;
import com.ruoyi.backend.mapper.DistSalesLeadFollowLogMapper;
import com.ruoyi.backend.mapper.DistSalesLeadMapper;
import com.ruoyi.backend.mapper.DistSalesLeadPlanMapper;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.enums.SalesLeadFollowMethod;
import com.ruoyi.backend.enums.SalesLeadLevel;
import com.ruoyi.backend.enums.SalesLeadPlanStatus;
import com.ruoyi.backend.enums.SalesLeadSource;
import com.ruoyi.backend.enums.SalesLeadStatus;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.backend.service.SalesLeadService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 业务员 App 线索管理实现。
 *
 * <p>所有读取和写入均以登录业务员作为数据边界。客户端即使伪造门店、负责人或计划 ID，
 * 也无法读取或修改不属于本人的线索。执行记录必须关联处于待执行状态的计划。</p>
 */
@Service
@RequiredArgsConstructor
public class SalesLeadServiceImpl implements SalesLeadService {

    private final DistSalesLeadMapper leadMapper;
    private final DistSalesLeadPlanMapper planMapper;
    private final DistSalesLeadFollowLogMapper followLogMapper;
    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;

    @Override
    public IPage<SalesLeadListVO> listForSalesman(Long salesmanId, SalesLeadQueryDTO queryDTO) {
        return listForStore(salesmanId, queryDTO, false);
    }

    @Override
    public IPage<SalesLeadListVO> listUnassignedForSalesman(Long salesmanId, SalesLeadQueryDTO queryDTO) {
        return listForStore(salesmanId, queryDTO, true);
    }

    @Override
    public IPage<SalesLeadLedgerVO> listLedgerForSalesman(Long salesmanId, SalesLeadLedgerQueryDTO queryDTO) {
        SalesLeadLedgerQueryDTO query = queryDTO == null ? new SalesLeadLedgerQueryDTO() : queryDTO;
        int pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1 : query.getPageNum();
        int pageSize = query.getPageSize() == null || query.getPageSize() < 1 ? 10 : Math.min(query.getPageSize(), 50);
        if (query.getPlannedStartAt() != null && query.getPlannedEndAt() != null
            && query.getPlannedStartAt().isAfter(query.getPlannedEndAt())) {
            throw new ServiceException("计划开始时间不能晚于结束时间");
        }
        DistUser salesman = ensureSalesmanStore(salesmanId);
        SalesLeadPlanStatus planStatus = parsePlanStatus(query.getPlanStatus());
        // 当前项目未配置计划状态调度任务，因此在读取当前业务员台账前补齐逾期状态。
        // 仅更新本人、当前门店且仍待执行的历史计划，不会影响其他业务员的数据边界。
        planMapper.update(null, new LambdaUpdateWrapper<DistSalesLeadPlan>()
            .eq(DistSalesLeadPlan::getSalesmanId, salesmanId)
            .eq(DistSalesLeadPlan::getStoreId, salesman.getStoreId())
            .eq(DistSalesLeadPlan::getPlanStatus, SalesLeadPlanStatus.PENDING)
            .lt(DistSalesLeadPlan::getPlannedAt, LocalDateTime.now())
            .set(DistSalesLeadPlan::getPlanStatus, SalesLeadPlanStatus.OVERDUE));
        IPage<DistSalesLeadPlan> planPage = planMapper.selectPage(new Page<>(pageNum, pageSize),
            new LambdaQueryWrapper<DistSalesLeadPlan>()
                .eq(DistSalesLeadPlan::getSalesmanId, salesmanId)
                .eq(DistSalesLeadPlan::getStoreId, salesman.getStoreId())
                .eq(planStatus != null, DistSalesLeadPlan::getPlanStatus, planStatus)
                .ge(query.getPlannedStartAt() != null, DistSalesLeadPlan::getPlannedAt, query.getPlannedStartAt())
                .le(query.getPlannedEndAt() != null, DistSalesLeadPlan::getPlannedAt, query.getPlannedEndAt())
                .orderByDesc(DistSalesLeadPlan::getPlannedAt)
                .orderByDesc(DistSalesLeadPlan::getId));
        List<Long> leadIds = planPage.getRecords().stream().map(DistSalesLeadPlan::getLeadId).collect(Collectors.toList());
        Map<Long, DistSalesLead> leads = leadIds.isEmpty() ? new HashMap<>() : leadMapper.selectBatchIds(leadIds).stream()
            // 台账必须再次核对门店和负责人，防止历史脏数据借由计划记录泄露客户信息。
            .filter(lead -> salesmanId.equals(lead.getAssignedSalesmanId()) && salesman.getStoreId().equals(lead.getStoreId()))
            .collect(Collectors.toMap(DistSalesLead::getId, lead -> lead));
        Page<SalesLeadLedgerVO> result = new Page<>(planPage.getCurrent(), planPage.getSize(), planPage.getTotal());
        result.setRecords(planPage.getRecords().stream().map(plan -> {
            DistSalesLead lead = leads.get(plan.getLeadId());
            return SalesLeadLedgerVO.builder()
                .planId(plan.getId())
                .leadId(plan.getLeadId())
                .customerName(lead == null ? null : lead.getCustomerName())
                .customerPhone(lead == null ? null : lead.getCustomerPhone())
                .desiredCarModelName(lead == null ? null : lead.getDesiredCarModelName())
                .leadStatus(lead == null ? null : lead.getLeadStatus())
                .plannedAt(plan.getPlannedAt())
                .followMethod(plan.getFollowMethod())
                .planContent(plan.getPlanContent())
                .planStatus(plan.getPlanStatus())
                .completedAt(plan.getCompletedAt())
                .build();
        }).collect(Collectors.toList()));
        return result;
    }

    private IPage<SalesLeadListVO> listForStore(Long salesmanId, SalesLeadQueryDTO queryDTO, boolean unassignedOnly) {
        SalesLeadQueryDTO query = queryDTO == null ? new SalesLeadQueryDTO() : queryDTO;
        int pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1 : query.getPageNum();
        int pageSize = query.getPageSize() == null || query.getPageSize() < 1 ? 10 : Math.min(query.getPageSize(), 50);
        DistUser salesman = ensureSalesmanStore(salesmanId);
        SalesLeadSource source = parseSource(query.getSource());
        SalesLeadLevel leadLevel = parseLevel(query.getLeadLevel());
        SalesLeadStatus leadStatus = parseStatus(query.getLeadStatus());
        IPage<DistSalesLead> leadPage = leadMapper.selectPage(new Page<>(pageNum, pageSize), new LambdaQueryWrapper<DistSalesLead>()
            .eq(DistSalesLead::getStoreId, salesman.getStoreId())
            .eq(!unassignedOnly, DistSalesLead::getAssignedSalesmanId, salesmanId)
            .isNull(unassignedOnly, DistSalesLead::getAssignedSalesmanId)
            .eq(source != null, DistSalesLead::getSource, source)
            .eq(leadLevel != null, DistSalesLead::getLeadLevel, leadLevel)
            // 待领取页只展示仍可领取的有效线索，终态线索不得以客户资料形式暴露给全门店业务员。
            .in(unassignedOnly, DistSalesLead::getLeadStatus, SalesLeadStatus.PENDING, SalesLeadStatus.FOLLOWING)
            .eq(leadStatus != null, DistSalesLead::getLeadStatus, leadStatus)
            .eq(query.getDesiredCarModelId() != null, DistSalesLead::getDesiredCarModelId, query.getDesiredCarModelId())
            .and(StringUtils.hasText(query.getKeyword()), wrapper -> wrapper
                .like(DistSalesLead::getCustomerName, trim(query.getKeyword()))
                .or()
                .like(DistSalesLead::getCustomerPhone, trim(query.getKeyword())))
            .orderByDesc(DistSalesLead::getLatestFollowedAt)
            .orderByDesc(DistSalesLead::getCreateTime));
        return toListPage(leadPage, unassignedOnly ? null : salesmanId);
    }

    /**
     * 列表页仅需最近一条执行内容。先按当前页线索批量读取日志，再以内存映射回填，
     * 避免每条线索额外查询一次日志表造成 N+1 查询。
     */
    private IPage<SalesLeadListVO> toListPage(IPage<DistSalesLead> leadPage, Long salesmanId) {
        Map<Long, String> latestFollowContent = new HashMap<>();
        List<Long> leadIds = leadPage.getRecords().stream().map(DistSalesLead::getId).collect(Collectors.toList());
        if (!leadIds.isEmpty() && salesmanId != null) {
            List<DistSalesLeadFollowLog> logs = followLogMapper.selectList(new LambdaQueryWrapper<DistSalesLeadFollowLog>()
                .in(DistSalesLeadFollowLog::getLeadId, leadIds)
                // 线索可能在后台重新分配，列表不能把前任负责人的跟进内容暴露给现负责人。
                .eq(DistSalesLeadFollowLog::getSalesmanId, salesmanId)
                .orderByDesc(DistSalesLeadFollowLog::getFollowedAt)
                .orderByDesc(DistSalesLeadFollowLog::getId));
            for (DistSalesLeadFollowLog log : logs) {
                latestFollowContent.putIfAbsent(log.getLeadId(), log.getFollowContent());
            }
        }
        Page<SalesLeadListVO> result = new Page<>(leadPage.getCurrent(), leadPage.getSize(), leadPage.getTotal());
        result.setRecords(leadPage.getRecords().stream()
            .map(lead -> SalesLeadListVO.builder()
                .id(lead.getId())
                .customerName(lead.getCustomerName())
                .customerPhone(lead.getCustomerPhone())
                .desiredCarModelId(lead.getDesiredCarModelId())
                .desiredCarModelName(lead.getDesiredCarModelName())
                .source(lead.getSource())
                .leadLevel(lead.getLeadLevel())
                .leadStatus(lead.getLeadStatus())
                .createTime(lead.getCreateTime())
                .latestFollowedAt(lead.getLatestFollowedAt())
                .latestFollowContent(latestFollowContent.get(lead.getId()))
                .build())
            .collect(Collectors.toList()));
        return result;
    }

    @Override
    public SalesLeadDetailVO getDetailForSalesman(Long salesmanId, Long leadId) {
        DistSalesLead lead = requireAssignedLead(salesmanId, leadId);
        List<DistSalesLeadPlan> plans = planMapper.selectList(new LambdaQueryWrapper<DistSalesLeadPlan>()
            .eq(DistSalesLeadPlan::getLeadId, leadId)
            .eq(DistSalesLeadPlan::getSalesmanId, salesmanId)
            .orderByDesc(DistSalesLeadPlan::getPlannedAt));
        List<DistSalesLeadFollowLog> logs = followLogMapper.selectList(new LambdaQueryWrapper<DistSalesLeadFollowLog>()
            .eq(DistSalesLeadFollowLog::getLeadId, leadId)
            .eq(DistSalesLeadFollowLog::getSalesmanId, salesmanId)
            .orderByDesc(DistSalesLeadFollowLog::getFollowedAt));
        return SalesLeadDetailVO.builder().lead(lead).plans(plans).followLogs(logs).build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createForSalesman(Long salesmanId, SalesLeadCreateDTO createDTO) {
        DistUser salesman = ensureSalesmanStore(salesmanId);
        DistUser customer = resolveManualLeadCustomer(createDTO);
        String phone = customer == null ? trim(createDTO.getCustomerPhone()) : trim(customer.getPhone());
        DistSalesLead existing = leadMapper.selectOne(new LambdaQueryWrapper<DistSalesLead>()
            .eq(DistSalesLead::getStoreId, salesman.getStoreId())
            .eq(DistSalesLead::getCustomerPhone, phone)
            .eq(DistSalesLead::getAssignedSalesmanId, salesmanId)
            .notIn(DistSalesLead::getLeadStatus, SalesLeadStatus.ORDERED, SalesLeadStatus.INVALID)
            .last("limit 1"));
        if (existing != null) {
            return existing.getId();
        }
        DistSalesLead lead = new DistSalesLead();
        lead.setStoreId(salesman.getStoreId());
        // 已关联平台注册客户时，姓名和手机号必须使用用户主数据，不能信任客户端快照，
        // 否则可伪造 customerUserId 并在订单同步时抢占他人的成交线索。
        lead.setCustomerUserId(customer == null ? null : customer.getId());
        lead.setCustomerName(customer == null ? trim(createDTO.getCustomerName()) : resolveCustomerName(customer));
        lead.setCustomerPhone(phone);
        lead.setDesiredCarModelId(createDTO.getDesiredCarModelId());
        lead.setDesiredCarModelName(trimToNull(createDTO.getDesiredCarModelName()));
        lead.setSource(SalesLeadSource.MANUAL);
        lead.setLeadLevel(normalizeLevel(createDTO.getLeadLevel()));
        lead.setLeadStatus(SalesLeadStatus.PENDING);
        lead.setAssignedSalesmanId(salesmanId);
        lead.setAssignedAt(LocalDateTime.now());
        leadMapper.insert(lead);
        return lead.getId();
    }

    /**
     * 客户选择门店时创建意向线索。客户的推广业务员属于该门店才自动承担负责人，
     * 否则线索保持待分配，不能因为客户请求参数而将其分给任意业务员。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createStoreInterest(Long customerId, SalesLeadInterestCreateDTO createDTO) {
        DistUser customer = distUserService.getById(customerId);
        if (customer == null) {
            throw new ServiceException("当前客户不存在");
        }
        requireActiveStore(createDTO.getStoreId());
        DistSalesLead existing = leadMapper.selectOne(new LambdaQueryWrapper<DistSalesLead>()
            .eq(DistSalesLead::getStoreId, createDTO.getStoreId())
            .eq(DistSalesLead::getCustomerUserId, customerId)
            .eq(DistSalesLead::getDesiredCarModelId, createDTO.getDesiredCarModelId())
            .notIn(DistSalesLead::getLeadStatus, SalesLeadStatus.ORDERED, SalesLeadStatus.INVALID)
            .last("limit 1"));
        if (existing != null) {
            return existing.getId();
        }
        Long salesmanId = resolveStoreSalesman(customer.getReferrerId(), createDTO.getStoreId());
        DistSalesLead lead = new DistSalesLead();
        lead.setStoreId(createDTO.getStoreId());
        lead.setCustomerUserId(customerId);
        lead.setCustomerName(resolveCustomerName(customer));
        lead.setCustomerPhone(trim(customer.getPhone()));
        lead.setDesiredCarModelId(createDTO.getDesiredCarModelId());
        lead.setDesiredCarModelName(trimToNull(createDTO.getDesiredCarModelName()));
        lead.setSource(SalesLeadSource.STORE_INTEREST);
        lead.setLeadLevel(SalesLeadLevel.C);
        lead.setLeadStatus(SalesLeadStatus.PENDING);
        lead.setAssignedSalesmanId(salesmanId);
        lead.setAssignedAt(salesmanId == null ? null : LocalDateTime.now());
        leadMapper.insert(lead);
        return lead.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPlan(Long salesmanId, Long leadId, SalesLeadPlanCreateDTO createDTO) {
        DistSalesLead lead = requireActiveAssignedLead(salesmanId, leadId);
        SalesLeadFollowMethod followMethod = createDTO.getFollowMethod();
        // 先以活动状态条件更新锁定线索，成功后才插入计划，避免已成交或失效线索并发落入待执行计划。
        if (leadMapper.update(null, new LambdaUpdateWrapper<DistSalesLead>()
            .eq(DistSalesLead::getId, leadId)
            .eq(DistSalesLead::getStoreId, lead.getStoreId())
            .eq(DistSalesLead::getAssignedSalesmanId, salesmanId)
            .in(DistSalesLead::getLeadStatus, SalesLeadStatus.PENDING, SalesLeadStatus.FOLLOWING)
            .set(DistSalesLead::getLeadStatus, SalesLeadStatus.FOLLOWING)) != 1) {
            throw new ServiceException("线索状态已变化，请刷新后重试");
        }
        DistSalesLeadPlan plan = new DistSalesLeadPlan();
        plan.setLeadId(leadId);
        plan.setStoreId(lead.getStoreId());
        plan.setSalesmanId(salesmanId);
        plan.setPlannedAt(createDTO.getPlannedAt());
        plan.setFollowMethod(followMethod);
        plan.setPlanContent(trim(createDTO.getPlanContent()));
        plan.setPlanStatus(SalesLeadPlanStatus.PENDING);
        planMapper.insert(plan);
        return plan.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void claimUnassignedLead(Long salesmanId, Long leadId) {
        DistUser salesman = ensureSalesmanStore(salesmanId);
        if (leadMapper.update(null, new LambdaUpdateWrapper<DistSalesLead>()
            .eq(DistSalesLead::getId, leadId)
            .eq(DistSalesLead::getStoreId, salesman.getStoreId())
            .isNull(DistSalesLead::getAssignedSalesmanId)
            .in(DistSalesLead::getLeadStatus, SalesLeadStatus.PENDING, SalesLeadStatus.FOLLOWING)
            .set(DistSalesLead::getAssignedSalesmanId, salesmanId)
            .set(DistSalesLead::getAssignedAt, LocalDateTime.now())) != 1) {
            throw new ServiceException("线索已被领取、已成交或不属于当前门店");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long executePlan(Long salesmanId, Long planId, SalesLeadPlanExecuteDTO executeDTO) {
        // 计划已保存所属线索，客户端无需重复传 leadId；查询时仍限定当前业务员，防止枚举计划编号越权执行。
        DistSalesLeadPlan plan = planMapper.selectOne(new LambdaQueryWrapper<DistSalesLeadPlan>()
            .eq(DistSalesLeadPlan::getId, planId)
            .eq(DistSalesLeadPlan::getSalesmanId, salesmanId)
            .last("limit 1"));
        if (plan == null) {
            throw new ServiceException("跟进计划不存在或不属于当前业务员");
        }
        if (plan.getPlanStatus() != SalesLeadPlanStatus.PENDING && plan.getPlanStatus() != SalesLeadPlanStatus.OVERDUE) {
            throw new ServiceException("仅待执行或已逾期的跟进计划可以提交执行记录");
        }
        LocalDateTime followedAt = executeDTO.getFollowedAt() == null ? LocalDateTime.now() : executeDTO.getFollowedAt();
        if (followedAt.isAfter(LocalDateTime.now().plusMinutes(1))) {
            throw new ServiceException("实际跟进时间不能晚于当前时间");
        }
        if (followedAt.isBefore(plan.getPlannedAt())) {
            throw new ServiceException("实际跟进时间不能早于计划跟进时间");
        }
        DistSalesLead lead = requireActiveAssignedLead(salesmanId, plan.getLeadId());
        Long leadId = lead.getId();
        // 用活动状态的条件更新持有线索行锁，阻止订单成交或线索失效与写入执行日志并发交错。
        if (leadMapper.update(null, new LambdaUpdateWrapper<DistSalesLead>()
            .eq(DistSalesLead::getId, leadId)
            .eq(DistSalesLead::getStoreId, lead.getStoreId())
            .eq(DistSalesLead::getAssignedSalesmanId, salesmanId)
            .in(DistSalesLead::getLeadStatus, SalesLeadStatus.PENDING, SalesLeadStatus.FOLLOWING)
            .set(DistSalesLead::getLeadStatus, SalesLeadStatus.FOLLOWING)
            .set(DistSalesLead::getLatestFollowedAt, followedAt)) != 1) {
            throw new ServiceException("线索状态已变化，请刷新后重试");
        }
        if (planMapper.update(null, new LambdaUpdateWrapper<DistSalesLeadPlan>()
            .eq(DistSalesLeadPlan::getId, planId)
            .in(DistSalesLeadPlan::getPlanStatus, SalesLeadPlanStatus.PENDING, SalesLeadPlanStatus.OVERDUE)
            .set(DistSalesLeadPlan::getPlanStatus, SalesLeadPlanStatus.COMPLETED)
            .set(DistSalesLeadPlan::getCompletedAt, followedAt)) != 1) {
            throw new ServiceException("跟进计划状态已变化，请刷新后重试");
        }
        DistSalesLeadFollowLog log = new DistSalesLeadFollowLog();
        log.setLeadId(leadId);
        log.setPlanId(planId);
        log.setStoreId(lead.getStoreId());
        log.setSalesmanId(salesmanId);
        log.setFollowMethod(plan.getFollowMethod());
        log.setFollowContent(trim(executeDTO.getFollowContent()));
        log.setFollowResult(trimToNull(executeDTO.getFollowResult()));
        log.setAttachmentUrls(trimToNull(executeDTO.getAttachmentUrls()));
        log.setFollowedAt(followedAt);
        followLogMapper.insert(log);
        if (executeDTO.getNextPlannedAt() != null || StringUtils.hasText(executeDTO.getNextPlanContent())) {
            if (executeDTO.getNextPlannedAt() == null || !StringUtils.hasText(executeDTO.getNextPlanContent())) {
                throw new ServiceException("下次跟进时间和计划内容必须同时填写");
            }
            if (!executeDTO.getNextPlannedAt().isAfter(followedAt)) {
                throw new ServiceException("下次跟进时间必须晚于本次实际跟进时间");
            }
            if (!executeDTO.getNextPlannedAt().isAfter(LocalDateTime.now())) {
                throw new ServiceException("下次跟进时间必须晚于当前时间");
            }
            DistSalesLeadPlan nextPlan = new DistSalesLeadPlan();
            nextPlan.setLeadId(leadId);
            nextPlan.setStoreId(lead.getStoreId());
            nextPlan.setSalesmanId(salesmanId);
            nextPlan.setPlannedAt(executeDTO.getNextPlannedAt());
            nextPlan.setFollowMethod(plan.getFollowMethod());
            nextPlan.setPlanContent(trim(executeDTO.getNextPlanContent()));
            nextPlan.setPlanStatus(SalesLeadPlanStatus.PENDING);
            planMapper.insert(nextPlan);
        }
        return log.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatusForSalesman(Long salesmanId, Long leadId, SalesLeadStatusUpdateDTO updateDTO) {
        DistSalesLead lead = requireActiveAssignedLead(salesmanId, leadId);
        if (updateDTO.getLeadStatus() != SalesLeadStatus.INVALID) {
            throw new ServiceException("业务员仅可将线索更新为失效，成交和跟进中状态由业务动作自动维护");
        }
        String invalidReason = trimToNull(updateDTO.getInvalidReason());
        if (invalidReason == null) {
            throw new ServiceException("线索失效时必须填写失效原因");
        }
        // 条件更新同时校验归属、门店和当前状态，避免订单成交与人工标记失效发生并发覆盖。
        if (leadMapper.update(null, new LambdaUpdateWrapper<DistSalesLead>()
            .eq(DistSalesLead::getId, leadId)
            .eq(DistSalesLead::getStoreId, lead.getStoreId())
            .eq(DistSalesLead::getAssignedSalesmanId, salesmanId)
            .in(DistSalesLead::getLeadStatus, SalesLeadStatus.PENDING, SalesLeadStatus.FOLLOWING)
            .set(DistSalesLead::getLeadStatus, SalesLeadStatus.INVALID)
            .set(DistSalesLead::getInvalidReason, invalidReason)) != 1) {
            throw new ServiceException("线索状态已变化，请刷新后重试");
        }
        // 线索失效后，未执行计划不再允许继续执行；同步关闭避免台账保留无法执行的待办。
        planMapper.update(null, new LambdaUpdateWrapper<DistSalesLeadPlan>()
            .eq(DistSalesLeadPlan::getLeadId, leadId)
            .eq(DistSalesLeadPlan::getStoreId, lead.getStoreId())
            .eq(DistSalesLeadPlan::getSalesmanId, salesmanId)
            .in(DistSalesLeadPlan::getPlanStatus, SalesLeadPlanStatus.PENDING, SalesLeadPlanStatus.OVERDUE)
            .set(DistSalesLeadPlan::getPlanStatus, SalesLeadPlanStatus.CANCELLED)
            .set(DistSalesLeadPlan::getCancelledReason, invalidReason));
    }

    /**
     * 订单创建后同步线索。客户通过推广业务员进入且该业务员属于订单门店时才自动分配；
     * 否则保留门店归属但不猜测负责人，交由门店后续分配，避免跨店数据泄露和佣金关系误判。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void syncOrderedLead(CarOrder order, DistUser customer) {
        if (order == null || order.getId() == null || order.getStoreId() == null || customer == null) {
            return;
        }
        requireActiveStore(order.getStoreId());
        DistSalesLead existing = leadMapper.selectOne(new LambdaQueryWrapper<DistSalesLead>()
            .eq(DistSalesLead::getConvertedOrderId, order.getId())
            .last("limit 1"));
        if (existing != null) {
            return;
        }
        Long salesmanId = resolveOrderSalesman(order);
        // 客户已经在该门店有开放意向时，将原线索转化为成交，不能再新增一条并行线索。
        DistSalesLead openLead = leadMapper.selectOne(new LambdaQueryWrapper<DistSalesLead>()
            .eq(DistSalesLead::getStoreId, order.getStoreId())
            .eq(DistSalesLead::getCustomerUserId, order.getCustomerUserId())
            .in(DistSalesLead::getLeadStatus, SalesLeadStatus.PENDING, SalesLeadStatus.FOLLOWING)
            .orderByDesc(DistSalesLead::getCreateTime)
            .last("limit 1"));
        if (openLead != null) {
            Long ownerId = openLead.getAssignedSalesmanId() != null ? openLead.getAssignedSalesmanId() : salesmanId;
            if (leadMapper.update(null, new LambdaUpdateWrapper<DistSalesLead>()
                .eq(DistSalesLead::getId, openLead.getId())
            .in(DistSalesLead::getLeadStatus, SalesLeadStatus.PENDING, SalesLeadStatus.FOLLOWING)
                .set(DistSalesLead::getLeadStatus, SalesLeadStatus.ORDERED)
                .set(DistSalesLead::getLeadLevel, SalesLeadLevel.A)
                .set(DistSalesLead::getConvertedOrderId, order.getId())
                .set(ownerId != null, DistSalesLead::getAssignedSalesmanId, ownerId)
                .set(ownerId != null, DistSalesLead::getAssignedAt, LocalDateTime.now())) != 1) {
                throw new ServiceException("线索状态已变化，无法同步订单转化");
            }
            return;
        }
        DistSalesLead lead = new DistSalesLead();
        lead.setStoreId(order.getStoreId());
        lead.setCustomerUserId(order.getCustomerUserId());
        lead.setCustomerName(resolveCustomerName(customer));
        // 下单用户的历史资料可能尚未补齐手机号；线索同步不能因此回滚已经创建的订单，
        // 保留空字符串作为快照值，待门店补录后再更新客户资料。
        lead.setCustomerPhone(trim(customer.getPhone()));
        lead.setSource(SalesLeadSource.ORDER);
        lead.setLeadLevel(SalesLeadLevel.A);
        lead.setLeadStatus(SalesLeadStatus.ORDERED);
        lead.setAssignedSalesmanId(salesmanId);
        lead.setAssignedAt(salesmanId == null ? null : LocalDateTime.now());
        lead.setConvertedOrderId(order.getId());
        leadMapper.insert(lead);
    }

    private DistSalesLead requireAssignedLead(Long salesmanId, Long leadId) {
        DistUser salesman = ensureSalesmanStore(salesmanId);
        DistSalesLead lead = leadMapper.selectById(leadId);
        if (lead == null || !salesmanId.equals(lead.getAssignedSalesmanId()) || !salesman.getStoreId().equals(lead.getStoreId())) {
            throw new ServiceException("线索不存在或不属于当前业务员");
        }
        return lead;
    }

    private DistSalesLead requireActiveAssignedLead(Long salesmanId, Long leadId) {
        DistSalesLead lead = requireAssignedLead(salesmanId, leadId);
        if (lead.getLeadStatus() == SalesLeadStatus.ORDERED || lead.getLeadStatus() == SalesLeadStatus.INVALID) {
            throw new ServiceException("已成交或已失效线索不能继续跟进");
        }
        return lead;
    }

    private DistUser ensureSalesmanStore(Long salesmanId) {
        DistUser salesman = distUserService.getById(salesmanId);
        if (salesman == null || salesman.getStoreId() == null
            || salesman.getRoleType() != DistUserRoleType.SALESMAN
            || Boolean.TRUE.equals(salesman.getStatus())) {
            throw new ServiceException("当前业务员未绑定门店，不能操作客户线索");
        }
        requireActiveStore(salesman.getStoreId());
        return salesman;
    }

    private Long resolveOrderSalesman(CarOrder order) {
        return resolveStoreSalesman(order.getReferrerUserId(), order.getStoreId());
    }

    private Long resolveStoreSalesman(Long salesmanId, Long storeId) {
        if (salesmanId == null || storeId == null) {
            return null;
        }
        DistUser salesman = distUserService.getById(salesmanId);
        return salesman != null && salesman.getRoleType() == DistUserRoleType.SALESMAN
            && !Boolean.TRUE.equals(salesman.getStatus()) && storeId.equals(salesman.getStoreId()) ? salesman.getId() : null;
    }

    private void requireActiveStore(Long storeId) {
        DistStore store = storeId == null ? null : distStoreService.getById(storeId);
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("门店不存在或已停用");
        }
    }

    private String resolveCustomerName(DistUser customer) {
        String realName = trimToNull(customer.getRealName());
        return realName != null ? realName : trim(customer.getUsername());
    }

    private SalesLeadSource parseSource(String source) {
        if (!StringUtils.hasText(source)) {
            return null;
        }
        SalesLeadSource result = SalesLeadSource.fromCode(trim(source));
        if (result == null) {
            throw new ServiceException("线索来源不合法");
        }
        return result;
    }

    private SalesLeadLevel parseLevel(String level) {
        if (!StringUtils.hasText(level)) {
            return null;
        }
        return normalizeLevel(level);
    }

    private SalesLeadStatus parseStatus(String status) {
        if (!StringUtils.hasText(status)) {
            return null;
        }
        SalesLeadStatus result = SalesLeadStatus.fromCode(trim(status));
        if (result == null) {
            throw new ServiceException("线索状态不合法");
        }
        return result;
    }

    private SalesLeadPlanStatus parsePlanStatus(String status) {
        if (!StringUtils.hasText(status)) {
            return null;
        }
        SalesLeadPlanStatus result = SalesLeadPlanStatus.fromCode(trim(status));
        if (result == null) {
            throw new ServiceException("跟进计划状态不合法");
        }
        return result;
    }

    private DistUser resolveManualLeadCustomer(SalesLeadCreateDTO createDTO) {
        if (createDTO.getCustomerUserId() == null) {
            return null;
        }
        DistUser customer = distUserService.getById(createDTO.getCustomerUserId());
        if (customer == null || customer.getRoleType() != DistUserRoleType.OWNER || Boolean.TRUE.equals(customer.getStatus())) {
            throw new ServiceException("关联客户不存在或不可用");
        }
        if (!trim(customer.getPhone()).equals(trim(createDTO.getCustomerPhone()))) {
            throw new ServiceException("关联客户手机号与录入手机号不一致");
        }
        return customer;
    }

    private SalesLeadLevel normalizeLevel(String level) {
        String value = StringUtils.hasText(level) ? trim(level).toUpperCase() : "C";
        SalesLeadLevel leadLevel = SalesLeadLevel.fromCode(value);
        if (leadLevel == null) {
            throw new ServiceException("线索等级仅支持 A、B、C");
        }
        return leadLevel;
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private String trimToNull(String value) {
        String result = trim(value);
        return result.isEmpty() ? null : result;
    }
}
