package com.ruoyi.server.service;


import static org.apache.commons.lang3.StringUtils.trimToNull;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.DistSalesLead;
import com.ruoyi.server.entity.domain.DistSalesLeadFollowLog;
import com.ruoyi.server.entity.domain.DistSalesLeadPlan;
import com.ruoyi.server.entity.domain.DistSalesLeadOrder;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.SalesLeadCreateDTO;
import com.ruoyi.server.entity.dto.SalesLeadFollowCreateDTO;
import com.ruoyi.server.entity.dto.SalesLeadFollowLogQueryDTO;
import com.ruoyi.server.entity.dto.SalesLeadInterestCreateDTO;
import com.ruoyi.server.entity.dto.SalesLeadLedgerQueryDTO;
import com.ruoyi.server.entity.dto.SalesLeadPlanCreateDTO;
import com.ruoyi.server.entity.dto.SalesLeadPlanExecuteDTO;
import com.ruoyi.server.entity.dto.SalesLeadQueryDTO;
import com.ruoyi.server.entity.dto.SalesLeadStatusUpdateDTO;
import com.ruoyi.server.entity.vo.SalesLeadDetailVO;
import com.ruoyi.server.entity.vo.SalesLeadFollowLogVO;
import com.ruoyi.server.entity.vo.SalesLeadLedgerVO;
import com.ruoyi.server.entity.vo.SalesLeadListVO;
import com.ruoyi.server.entity.vo.SalesLeadOrderCountVO;
import com.ruoyi.server.entity.vo.SalesLeadOrderVO;
import com.ruoyi.server.mapper.DistSalesLeadFollowLogMapper;
import com.ruoyi.server.mapper.DistSalesLeadMapper;
import com.ruoyi.server.mapper.DistSalesLeadPlanMapper;
import com.ruoyi.server.mapper.DistSalesLeadOrderMapper;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.enums.SalesLeadFollowMethod;
import com.ruoyi.server.enums.SalesLeadLevel;
import com.ruoyi.server.enums.SalesLeadPlanStatus;
import com.ruoyi.server.enums.SalesLeadSource;
import com.ruoyi.server.enums.SalesLeadStatus;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.PaymentType;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.service.ObjectStorageService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Arrays;
import java.util.LinkedHashSet;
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
@RequiredArgsConstructor(onConstructor_ = @org.springframework.beans.factory.annotation.Autowired)
public class SalesLeadService {

    private static final String FOLLOW_ATTACHMENT_FOLDER = "app/salesman/leads";
    private static final String BUSINESS_NEW_CAR = "new_car";
    private static final String SCENE_LEAD = "lead";

    private final DistSalesLeadMapper leadMapper;
    private final IBusinessOutboxService outboxService;
    private final DistSalesLeadPlanMapper planMapper;
    private final DistSalesLeadFollowLogMapper followLogMapper;
    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final DistSalesLeadOrderMapper leadOrderMapper;
    private final ObjectStorageService objectStorageService;

    /** 保留旧测试及外部组装代码的构造器兼容；订单归并功能需使用 Spring 注入的新构造器。 */
    public SalesLeadService(DistSalesLeadMapper leadMapper,
                            DistSalesLeadPlanMapper planMapper,
                            DistSalesLeadFollowLogMapper followLogMapper,
                            IDistUserService distUserService,
                            IDistStoreService distStoreService,
                            ObjectStorageService objectStorageService) {
        this(leadMapper, null, planMapper, followLogMapper, distUserService, distStoreService, null, objectStorageService);
    }

    public IPage<SalesLeadListVO> listForSalesman(Long salesmanId, SalesLeadQueryDTO queryDTO) {
        return listForStore(salesmanId, queryDTO, false);
    }

    /** 返回当前业务员成交车辆实际使用过的品牌，供列表筛选器展示。 */
    public Map<String, List<String>> getCustomerFilterOptions(Long salesmanId) {
        DistUser salesman = ensureSalesmanStore(salesmanId);
        List<String> brands = leadOrderMapper == null ? List.of()
            : leadOrderMapper.selectCompletedPurchaseBrands(salesman.getStoreId(), salesmanId);
        return Map.of("brands", brands);
    }

    public IPage<SalesLeadListVO> listUnassignedForSalesman(Long salesmanId, SalesLeadQueryDTO queryDTO) {
        return listForStore(salesmanId, queryDTO, true);
    }

    public IPage<SalesLeadLedgerVO> listLedgerForSalesman(Long salesmanId, SalesLeadLedgerQueryDTO queryDTO) {
        SalesLeadLedgerQueryDTO query = queryDTO == null ? new SalesLeadLedgerQueryDTO() : queryDTO;
        int pageNum = PageUtils.normalizePageNum(query.getPageNum());
        int pageSize = PageUtils.normalizePageSize(query.getPageSize(), 10, 50);
        if (query.getPlannedStartAt() != null && query.getPlannedEndAt() != null
            && query.getPlannedStartAt().isAfter(query.getPlannedEndAt())) {
            throw new ServiceException("计划开始时间不能晚于结束时间");
        }
        DistUser salesman = ensureSalesmanStore(salesmanId);
        SalesLeadPlanStatus planStatus = parsePlanStatus(query.getPlanStatus());
        SalesLeadFollowMethod followMethod = parseFollowMethod(query.getFollowMethod());
        SalesLeadSource source = parseSource(query.getSource());
        LocalDateTime now = LocalDateTime.now();
        List<Long> matchedLeadIds = null;
        if (StringUtils.hasText(query.getKeyword()) || source != null) {
            matchedLeadIds = leadMapper.selectList(new LambdaQueryWrapper<DistSalesLead>()
                .eq(DistSalesLead::getStoreId, salesman.getStoreId())
                .eq(DistSalesLead::getAssignedSalesmanId, salesmanId)
                .eq(source != null, DistSalesLead::getSource, source)
                .and(StringUtils.hasText(query.getKeyword()), wrapper -> wrapper
                    .like(DistSalesLead::getCustomerName, trim(query.getKeyword()))
                    .or()
                    .like(DistSalesLead::getCustomerPhone, trim(query.getKeyword()))))
                .stream().map(DistSalesLead::getId).collect(Collectors.toList());
            if (matchedLeadIds.isEmpty()) {
                return new Page<>(pageNum, pageSize, 0);
            }
        }
        LambdaQueryWrapper<DistSalesLeadPlan> planQuery = new LambdaQueryWrapper<DistSalesLeadPlan>()
            .eq(DistSalesLeadPlan::getSalesmanId, salesmanId)
            .eq(DistSalesLeadPlan::getStoreId, salesman.getStoreId());
        if (matchedLeadIds != null) {
            planQuery.in(DistSalesLeadPlan::getLeadId, matchedLeadIds);
        }
        applyPlanStatusFilter(planQuery, planStatus, now);
        planQuery
            .eq(followMethod != null, DistSalesLeadPlan::getFollowMethod, followMethod)
            .ge(query.getPlannedStartAt() != null, DistSalesLeadPlan::getPlannedAt, query.getPlannedStartAt())
            .le(query.getPlannedEndAt() != null, DistSalesLeadPlan::getPlannedAt, query.getPlannedEndAt())
            .orderByDesc(DistSalesLeadPlan::getPlannedAt)
            .orderByDesc(DistSalesLeadPlan::getId);
        IPage<DistSalesLeadPlan> planPage = planMapper.selectPage(new Page<>(pageNum, pageSize), planQuery);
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
                .planStatus(resolvePlanStatus(plan, now))
                .completedAt(plan.getCompletedAt())
                .build();
        }).collect(Collectors.toList()));
        return result;
    }

    /**
     * 逾期是由计划时间和当前时间共同决定的派生状态，查询接口不应为了展示结果修改数据库。
     * 筛选“待执行”时排除已过期记录；筛选“已逾期”时同时兼容历史上已经落库的 OVERDUE 状态。
     */
    private void applyPlanStatusFilter(LambdaQueryWrapper<DistSalesLeadPlan> query,
                                       SalesLeadPlanStatus status, LocalDateTime now) {
        if (status == SalesLeadPlanStatus.PENDING) {
            query.eq(DistSalesLeadPlan::getPlanStatus, SalesLeadPlanStatus.PENDING)
                .ge(DistSalesLeadPlan::getPlannedAt, now);
        } else if (status == SalesLeadPlanStatus.OVERDUE) {
            query.and(scope -> scope.eq(DistSalesLeadPlan::getPlanStatus, SalesLeadPlanStatus.OVERDUE)
                .or(overdue -> overdue.eq(DistSalesLeadPlan::getPlanStatus, SalesLeadPlanStatus.PENDING)
                    .lt(DistSalesLeadPlan::getPlannedAt, now)));
        } else if (status != null) {
            query.eq(DistSalesLeadPlan::getPlanStatus, status);
        }
    }

    /** 历史 PENDING 记录到期后仅在响应中展示为逾期，持久化状态仍保留真实操作结果。 */
    private SalesLeadPlanStatus resolvePlanStatus(DistSalesLeadPlan plan, LocalDateTime now) {
        return plan.getPlanStatus() == SalesLeadPlanStatus.PENDING && plan.getPlannedAt() != null
            && plan.getPlannedAt().isBefore(now) ? SalesLeadPlanStatus.OVERDUE : plan.getPlanStatus();
    }

    /**
     * 查询实际发生的沟通日志，而不是跟进计划。
     *
     * <p>先得到当前业务员仍负责且仍属于当前门店的线索范围，再按该范围查询日志。
     * 线索转派后，历史日志保留原执行人并对新负责人完整可见，保证客户跟进连续性。</p>
     */
    public IPage<SalesLeadFollowLogVO> listFollowLogsForSalesman(Long salesmanId,
                                                                   SalesLeadFollowLogQueryDTO queryDTO) {
        SalesLeadFollowLogQueryDTO query = queryDTO == null ? new SalesLeadFollowLogQueryDTO() : queryDTO;
        int pageNum = PageUtils.normalizePageNum(query.getPageNum());
        int pageSize = PageUtils.normalizePageSize(query.getPageSize(), 10, 50);
        if (query.getFollowedStartAt() != null && query.getFollowedEndAt() != null
            && query.getFollowedStartAt().isAfter(query.getFollowedEndAt())) {
            throw new ServiceException("实际跟进开始时间不能晚于结束时间");
        }
        DistUser salesman = ensureSalesmanStore(salesmanId);
        SalesLeadFollowMethod followMethod = parseFollowMethod(query.getFollowMethod());
        List<DistSalesLead> leads = leadMapper.selectList(new LambdaQueryWrapper<DistSalesLead>()
            .eq(DistSalesLead::getStoreId, salesman.getStoreId())
            .eq(DistSalesLead::getAssignedSalesmanId, salesmanId)
            .and(StringUtils.hasText(query.getKeyword()), wrapper -> wrapper
                .like(DistSalesLead::getCustomerName, trim(query.getKeyword()))
                .or()
                .like(DistSalesLead::getCustomerPhone, trim(query.getKeyword()))));
        Map<Long, DistSalesLead> leadMap = leads.stream().collect(Collectors.toMap(DistSalesLead::getId, lead -> lead));
        if (leadMap.isEmpty()) {
            return new Page<>(pageNum, pageSize, 0);
        }
        IPage<DistSalesLeadFollowLog> logPage = followLogMapper.selectPage(new Page<>(pageNum, pageSize),
            new LambdaQueryWrapper<DistSalesLeadFollowLog>()
                .eq(DistSalesLeadFollowLog::getStoreId, salesman.getStoreId())
                .in(DistSalesLeadFollowLog::getLeadId, leadMap.keySet())
                .eq(followMethod != null, DistSalesLeadFollowLog::getFollowMethod, followMethod)
                .ge(query.getFollowedStartAt() != null, DistSalesLeadFollowLog::getFollowedAt, query.getFollowedStartAt())
                .le(query.getFollowedEndAt() != null, DistSalesLeadFollowLog::getFollowedAt, query.getFollowedEndAt())
                .orderByDesc(DistSalesLeadFollowLog::getFollowedAt)
                .orderByDesc(DistSalesLeadFollowLog::getId));
        Page<SalesLeadFollowLogVO> result = new Page<>(logPage.getCurrent(), logPage.getSize(), logPage.getTotal());
        result.setRecords(logPage.getRecords().stream().map(log -> {
            DistSalesLead lead = leadMap.get(log.getLeadId());
            return SalesLeadFollowLogVO.builder()
                .id(log.getId())
                .leadId(log.getLeadId())
                .customerName(lead.getCustomerName())
                .customerPhone(lead.getCustomerPhone())
                .desiredCarModelName(lead.getDesiredCarModelName())
                .leadLevel(lead.getLeadLevel())
                .followMethod(log.getFollowMethod())
                .followContent(log.getFollowContent())
                .followResult(log.getFollowResult())
                .followedAt(log.getFollowedAt())
                .build();
        }).collect(Collectors.toList()));
        return result;
    }

    private IPage<SalesLeadListVO> listForStore(Long salesmanId, SalesLeadQueryDTO queryDTO, boolean unassignedOnly) {
        SalesLeadQueryDTO query = queryDTO == null ? new SalesLeadQueryDTO() : queryDTO;
        int pageNum = PageUtils.normalizePageNum(query.getPageNum());
        int pageSize = PageUtils.normalizePageSize(query.getPageSize(), 10, 50);
        DistUser salesman = ensureSalesmanStore(salesmanId);
        SalesLeadSource source = parseSource(query.getSource());
        SalesLeadLevel leadLevel = parseLevel(query.getLeadLevel());
        SalesLeadStatus leadStatus = parseStatus(query.getLeadStatus());
        if (query.getPurchaseStartDate() != null && query.getPurchaseEndDate() != null
            && query.getPurchaseStartDate().isAfter(query.getPurchaseEndDate())) {
            throw new ServiceException("购车开始日期不能晚于结束日期");
        }
        boolean hasPurchaseFilters = StringUtils.hasText(query.getVehicleBrand())
            || query.getPurchaseStartDate() != null || query.getPurchaseEndDate() != null
            || StringUtils.hasText(query.getOrderStatus()) || StringUtils.hasText(query.getPaymentType());
        if (hasPurchaseFilters) {
            if (unassignedOnly || leadStatus != SalesLeadStatus.ORDERED || leadOrderMapper == null) {
                throw new ServiceException("购车筛选仅支持成交车主列表");
            }
            if (StringUtils.hasText(query.getOrderStatus()) && CarOrderStatus.fromCode(query.getOrderStatus()) == null) {
                throw new ServiceException("购车订单状态无效");
            }
            if (StringUtils.hasText(query.getPaymentType()) && !PaymentType.isValidPaymentType(query.getPaymentType())) {
                throw new ServiceException("付款方式无效");
            }
            return toListPage(leadOrderMapper.selectCompletedPage(new Page<>(pageNum, pageSize),
                salesman.getStoreId(), salesmanId, query), salesmanId);
        }
        List<Long> latestPlanLeadIds = null;
        if (StringUtils.hasText(query.getLatestPlanStatus())) {
            SalesLeadPlanStatus latestPlanStatus = parsePlanStatus(query.getLatestPlanStatus());
            latestPlanLeadIds = planMapper.selectLeadIdsByLatestStatus(salesman.getStoreId(), salesmanId,
                latestPlanStatus.getCode(), LocalDateTime.now());
            if (latestPlanLeadIds.isEmpty()) {
                return new Page<>(pageNum, pageSize, 0);
            }
        }
        IPage<DistSalesLead> leadPage = leadMapper.selectPage(new Page<>(pageNum, pageSize), new LambdaQueryWrapper<DistSalesLead>()
            .eq(DistSalesLead::getStoreId, salesman.getStoreId())
            .eq(!unassignedOnly, DistSalesLead::getAssignedSalesmanId, salesmanId)
            .isNull(unassignedOnly, DistSalesLead::getAssignedSalesmanId)
            .eq(source != null, DistSalesLead::getSource, source)
            .eq(leadLevel != null, DistSalesLead::getLeadLevel, leadLevel)
            // 待领取列表必须与领取操作使用相同的可领取状态，避免展示点击后必然失败的线索。
            .in(unassignedOnly, DistSalesLead::getLeadStatus,
                SalesLeadStatus.PENDING, SalesLeadStatus.FOLLOWING)
            .eq(leadStatus != null, DistSalesLead::getLeadStatus, leadStatus)
            .in(Boolean.TRUE.equals(query.getActiveOnly()) && leadStatus == null,
                DistSalesLead::getLeadStatus, SalesLeadStatus.PENDING, SalesLeadStatus.FOLLOWING)
            .eq(query.getDesiredCarModelId() != null, DistSalesLead::getDesiredCarModelId, query.getDesiredCarModelId())
            .in(latestPlanLeadIds != null, DistSalesLead::getId, latestPlanLeadIds)
            .and(StringUtils.hasText(query.getKeyword()), wrapper -> wrapper
                .like(DistSalesLead::getCustomerName, trim(query.getKeyword()))
                .or()
                .like(DistSalesLead::getCustomerPhone, trim(query.getKeyword())))
            .orderByDesc(DistSalesLead::getLatestOrderAt)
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
        Map<Long, SalesLeadOrderCountVO> orderCounts = new HashMap<>();
        List<Long> leadIds = leadPage.getRecords().stream().map(DistSalesLead::getId).collect(Collectors.toList());
        if (!leadIds.isEmpty() && salesmanId != null) {
            List<DistSalesLeadFollowLog> logs = followLogMapper.selectList(new LambdaQueryWrapper<DistSalesLeadFollowLog>()
                .in(DistSalesLeadFollowLog::getLeadId, leadIds)
                .orderByDesc(DistSalesLeadFollowLog::getFollowedAt)
                .orderByDesc(DistSalesLeadFollowLog::getId));
            for (DistSalesLeadFollowLog log : logs) {
                latestFollowContent.putIfAbsent(log.getLeadId(), log.getFollowContent());
            }
        }
        if (!leadIds.isEmpty() && leadOrderMapper != null) {
            for (SalesLeadOrderCountVO count : leadOrderMapper.selectCounts(leadIds)) {
                orderCounts.put(count.getLeadId(), count);
            }
        }
        Map<Long, SalesLeadListVO> vehicleSnapshots = new HashMap<>();
        if (!leadIds.isEmpty() && leadOrderMapper != null) {
            for (SalesLeadListVO vehicle : leadOrderMapper.selectLatestVehicleSnapshots(leadIds)) {
                vehicleSnapshots.putIfAbsent(vehicle.getId(), vehicle);
            }
        }
        Page<SalesLeadListVO> result = new Page<>(leadPage.getCurrent(), leadPage.getSize(), leadPage.getTotal());
        result.setRecords(leadPage.getRecords().stream()
            .map(lead -> {
                SalesLeadOrderCountVO orderCount = orderCounts.get(lead.getId());
                SalesLeadListVO vehicle = vehicleSnapshots.get(lead.getId());
                return SalesLeadListVO.builder()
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
                .businessType(lead.getBusinessType())
                .orderCount(orderCount == null ? 0 : orderCount.getOrderCount())
                .latestOrderAt(orderCount == null ? lead.getLatestOrderAt() : orderCount.getLatestOrderAt())
                .vehicleBrand(vehicle == null ? null : vehicle.getVehicleBrand())
                .vehicleModelName(vehicle == null ? null : vehicle.getVehicleModelName())
                .vehicleImagePath(vehicle == null ? null : vehicle.getVehicleImagePath())
                .purchaseTime(vehicle == null ? null : vehicle.getPurchaseTime())
                .build();
            })
            .collect(Collectors.toList()));
        return result;
    }

    public SalesLeadDetailVO getDetailForSalesman(Long salesmanId, Long leadId) {
        DistSalesLead lead = requireAssignedLead(salesmanId, leadId);
        List<DistSalesLeadPlan> plans = planMapper.selectList(new LambdaQueryWrapper<DistSalesLeadPlan>()
            .eq(DistSalesLeadPlan::getLeadId, leadId)
            .orderByDesc(DistSalesLeadPlan::getPlannedAt));
        List<DistSalesLeadFollowLog> logs = followLogMapper.selectList(new LambdaQueryWrapper<DistSalesLeadFollowLog>()
            .eq(DistSalesLeadFollowLog::getLeadId, leadId)
            .orderByDesc(DistSalesLeadFollowLog::getFollowedAt));
        List<SalesLeadOrderVO> orders = leadOrderMapper == null ? List.of() : leadOrderMapper.selectOrders(leadId);
        return SalesLeadDetailVO.builder().lead(lead).plans(plans).followLogs(logs).orders(orders).build();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createForSalesman(Long salesmanId, SalesLeadCreateDTO createDTO) {
        DistUser salesman = ensureSalesmanStore(salesmanId);
        DistUser customer = resolveManualLeadCustomer(createDTO);
        String phone = customer == null ? trim(createDTO.getCustomerPhone()) : trim(customer.getPhone());
        Long customerUserId = customer == null ? null : customer.getId();
        List<DistSalesLead> matches = leadMapper.selectByIdentity(
            salesman.getStoreId(), BUSINESS_NEW_CAR, customerUserId, phone);
        DistSalesLead existing = matches.isEmpty() ? null : matches.get(0);
        if (existing != null) {
            if (existing.getAssignedSalesmanId() == null) {
                // 同门店已有待分配活动线索时直接认领，避免再次插入相同客户。
                if (leadMapper.update(null, new LambdaUpdateWrapper<DistSalesLead>()
                    .eq(DistSalesLead::getId, existing.getId())
                    .eq(DistSalesLead::getStoreId, salesman.getStoreId())
                    .isNull(DistSalesLead::getAssignedSalesmanId)
                    .notIn(DistSalesLead::getLeadStatus, SalesLeadStatus.ORDERED, SalesLeadStatus.INVALID)
                    .set(DistSalesLead::getAssignedSalesmanId, salesmanId)
                    .set(DistSalesLead::getAssignedAt, LocalDateTime.now())) != 1) {
                    throw new ServiceException("线索归属已变化，请刷新后重试");
                }
                existing.setAssignedSalesmanId(salesmanId);
                existing.setAssignedAt(LocalDateTime.now());
                notifyLeadAssigned(existing);
                return existing.getId();
            }
            if (!salesmanId.equals(existing.getAssignedSalesmanId())) {
                throw new ServiceException("该客户在当前门店已有负责业务员，请勿重复补录");
            }
            return existing.getId();
        }
        DistSalesLead lead = new DistSalesLead();
        lead.setStoreId(salesman.getStoreId());
        lead.setBusinessType(BUSINESS_NEW_CAR);
        // 已关联平台注册客户时，姓名和手机号必须使用用户主数据，不能信任客户端快照，
        // 否则可伪造 customerUserId 并在订单同步时抢占他人的成交线索。
        lead.setCustomerUserId(customer == null ? null : customer.getId());
        lead.setCustomerName(customer == null ? trim(createDTO.getCustomerName()) : resolveCustomerName(customer));
        lead.setCustomerPhone(phone);
        lead.setDesiredCarModelId(createDTO.getDesiredCarModelId());
        lead.setDesiredCarModelName(trimToNull(createDTO.getDesiredCarModelName()));
        lead.setSource(SalesLeadSource.MANUAL);
        lead.setLeadLevel(normalizeLevel(createDTO.getLeadLevel()));
        // 手工录入首先保留为“线索”，由业务员确认后再转为意向客户。
        lead.setLeadStatus(SalesLeadStatus.LEAD);
        lead.setAssignedSalesmanId(salesmanId);
        lead.setAssignedAt(LocalDateTime.now());
        leadMapper.insert(lead);
        notifyLeadAssigned(lead);
        return lead.getId();
    }

    /**
     * 客户选择门店时创建意向线索。客户的推广业务员属于该门店才自动承担负责人，
     * 否则线索保持待分配，不能因为客户请求参数而将其分给任意业务员。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createStoreInterest(Long customerId, SalesLeadInterestCreateDTO createDTO) {
        DistUser customer = distUserService.getById(customerId);
        if (customer == null) {
            throw new ServiceException("当前客户不存在");
        }
        requireActiveStore(createDTO.getStoreId());
        List<DistSalesLead> matches = leadMapper.selectByIdentity(
            createDTO.getStoreId(), BUSINESS_NEW_CAR, customerId, trim(customer.getPhone()));
        DistSalesLead existing = matches.isEmpty() ? null : matches.get(0);
        if (existing != null) {
            return existing.getId();
        }
        Long salesmanId = resolveStoreSalesman(customer.getReferrerId(), createDTO.getStoreId());
        DistSalesLead lead = new DistSalesLead();
        lead.setStoreId(createDTO.getStoreId());
        lead.setBusinessType(BUSINESS_NEW_CAR);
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
        // 仅在线索首次创建且已确定归属业务员时通知；重复选店会直接返回历史线索，不重复打扰业务员。
        notifyLeadAssigned(lead);
        return lead.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createPlan(Long salesmanId, Long leadId, SalesLeadPlanCreateDTO createDTO) {
        DistSalesLead lead = requireActiveAssignedLead(salesmanId, leadId);
        SalesLeadFollowMethod followMethod = createDTO.getFollowMethod();
        // 先以活动状态条件更新锁定线索，成功后才插入计划，避免已成交或失效线索并发落入待执行计划。
        if (leadMapper.update(null, new LambdaUpdateWrapper<DistSalesLead>()
            .eq(DistSalesLead::getId, leadId)
            .eq(DistSalesLead::getStoreId, lead.getStoreId())
            .eq(DistSalesLead::getAssignedSalesmanId, salesmanId)
            .in(DistSalesLead::getLeadStatus,
                SalesLeadStatus.PENDING, SalesLeadStatus.FOLLOWING, SalesLeadStatus.ORDERED)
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
        appendLeadPlanCreatedEvent(lead, plan);
        return plan.getId();
    }

    /**
     * 上传跟进图片到当前业务员专属目录，并返回 ObjectKey。
     *
     * <p>业务日志必须持久化 ObjectKey，不能保存会过期的预签名访问地址。客户端仅在当次预览时
     * 根据 ObjectKey 获取临时读取地址；提交日志时服务端仍会复验对象键的业务员目录归属。</p>
     */
    public String uploadFollowAttachment(Long salesmanId, org.springframework.web.multipart.MultipartFile file) {
        ensureSalesmanStore(salesmanId);
        ObjectStorageUploadVo upload = objectStorageService.upload(file,
            FOLLOW_ATTACHMENT_FOLDER + "/" + salesmanId, ObjectStorageAccessPolicy.PUBLIC);
        return upload.getObjectKey();
    }

    /**
     * 原子提交一次已完成的实际沟通，并可选创建下一次计划。
     *
     * <p>过去页面把“下次跟进时间”作为当前计划时间，随后立即执行，必然违反
     * {@code followedAt >= plannedAt} 的约束。当前入口不再创建当前计划，直接记录已完成事实，
     * 仅把选填的下次时间保存为新的待执行计划。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public Long recordFollowForSalesman(Long salesmanId, Long leadId, SalesLeadFollowCreateDTO createDTO) {
        DistSalesLead lead = requireActiveAssignedLead(salesmanId, leadId);
        LocalDateTime followedAt = createDTO.getFollowedAt() == null ? LocalDateTime.now() : createDTO.getFollowedAt();
        if (followedAt.isAfter(LocalDateTime.now().plusMinutes(1))) {
            throw new ServiceException("实际跟进时间不能晚于当前时间");
        }
        validateNextPlan(createDTO.getNextPlannedAt(), createDTO.getNextPlanContent(), followedAt);
        String attachmentObjectKeys = normalizeFollowAttachmentObjectKeys(salesmanId, createDTO.getAttachmentUrls());
        if (leadMapper.update(null, new LambdaUpdateWrapper<DistSalesLead>()
            .eq(DistSalesLead::getId, leadId)
            .eq(DistSalesLead::getStoreId, lead.getStoreId())
            .eq(DistSalesLead::getAssignedSalesmanId, salesmanId)
            .in(DistSalesLead::getLeadStatus, SalesLeadStatus.PENDING, SalesLeadStatus.FOLLOWING)
            .set(DistSalesLead::getLeadStatus, SalesLeadStatus.FOLLOWING)
            .set(DistSalesLead::getLatestFollowedAt, followedAt)) != 1) {
            throw new ServiceException("线索状态已变化，请刷新后重试");
        }
        DistSalesLeadFollowLog log = new DistSalesLeadFollowLog();
        log.setLeadId(leadId);
        log.setStoreId(lead.getStoreId());
        log.setSalesmanId(salesmanId);
        log.setFollowMethod(createDTO.getFollowMethod());
        log.setFollowContent(trim(createDTO.getFollowContent()));
        log.setFollowResult(trimToNull(createDTO.getFollowResult()));
        log.setAttachmentUrls(attachmentObjectKeys);
        log.setFollowedAt(followedAt);
        followLogMapper.insert(log);
        if (createDTO.getNextPlannedAt() != null) {
            DistSalesLeadPlan nextPlan = new DistSalesLeadPlan();
            nextPlan.setLeadId(leadId);
            nextPlan.setStoreId(lead.getStoreId());
            nextPlan.setSalesmanId(salesmanId);
            nextPlan.setPlannedAt(createDTO.getNextPlannedAt());
            nextPlan.setFollowMethod(createDTO.getFollowMethod());
            nextPlan.setPlanContent(trim(createDTO.getNextPlanContent()));
            nextPlan.setPlanStatus(SalesLeadPlanStatus.PENDING);
            planMapper.insert(nextPlan);
            appendLeadPlanCreatedEvent(lead, nextPlan);
        }
        return log.getId();
    }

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
            throw new ServiceException("线索已被领取、已流失或不属于当前门店");
        }
        DistSalesLead claimedLead = leadMapper.selectById(leadId);
        if (claimedLead != null) {
            notifyLeadAssigned(claimedLead);
        }
    }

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
        log.setAttachmentUrls(normalizeFollowAttachmentObjectKeys(salesmanId, executeDTO.getAttachmentUrls()));
        log.setFollowedAt(followedAt);
        followLogMapper.insert(log);
        appendLeadOverdueProcessEvent(leadId, planId, "completed", "跟进计划已执行");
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
            appendLeadPlanCreatedEvent(lead, nextPlan);
        }
        return log.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateStatusForSalesman(Long salesmanId, Long leadId, SalesLeadStatusUpdateDTO updateDTO) {
        // LEAD 也属于业务员本人可操作的记录，因此这里不能使用只允许活动意向客户的校验。
        DistSalesLead lead = requireAssignedLead(salesmanId, leadId);
        SalesLeadStatus target = updateDTO.getLeadStatus();
        SalesLeadStatus current = lead.getLeadStatus();
        if (target == SalesLeadStatus.PENDING || target == SalesLeadStatus.FOLLOWING) {
            boolean convertLead = target == SalesLeadStatus.PENDING && current == SalesLeadStatus.LEAD;
            boolean editActiveStatus = (current == SalesLeadStatus.PENDING || current == SalesLeadStatus.FOLLOWING)
                && current != target;
            if (!convertLead && !editActiveStatus) {
                throw new ServiceException("当前客户状态不支持该操作");
            }
            if (leadMapper.update(null, new LambdaUpdateWrapper<DistSalesLead>()
                .eq(DistSalesLead::getId, leadId)
                .eq(DistSalesLead::getStoreId, lead.getStoreId())
                .eq(DistSalesLead::getAssignedSalesmanId, salesmanId)
                .eq(DistSalesLead::getLeadStatus, current)
                .set(DistSalesLead::getLeadStatus, target)) != 1) {
                throw new ServiceException("线索状态已变化，请刷新后重试");
            }
            notifyLeadStatusChanged(lead, target.getCode(), target.getMessage());
            return;
        }
        if (target != SalesLeadStatus.INVALID) {
            throw new ServiceException("仅支持转为意向客户或标记流失");
        }
        String invalidReason = trimToNull(updateDTO.getInvalidReason());
        if (invalidReason == null) {
            throw new ServiceException("线索流失时必须填写流失原因");
        }
        // 条件更新同时校验归属、门店和当前状态，避免订单成交与人工标记失效发生并发覆盖。
        if (leadMapper.update(null, new LambdaUpdateWrapper<DistSalesLead>()
                .eq(DistSalesLead::getId, leadId)
                .eq(DistSalesLead::getStoreId, lead.getStoreId())
                .eq(DistSalesLead::getAssignedSalesmanId, salesmanId)
                .in(DistSalesLead::getLeadStatus, SalesLeadStatus.LEAD, SalesLeadStatus.PENDING, SalesLeadStatus.FOLLOWING)
            .set(DistSalesLead::getLeadStatus, SalesLeadStatus.INVALID)
            .set(DistSalesLead::getInvalidReason, invalidReason)) != 1) {
            throw new ServiceException("线索状态已变化，请刷新后重试");
        }
        // 线索流失后，未执行计划不再允许继续执行；同步关闭避免台账和后台消息保留无法执行的待办。
        cancelPendingPlans(leadId, lead.getStoreId(), invalidReason);
        notifyLeadStatusChanged(lead, SalesLeadStatus.INVALID.getCode(), SalesLeadStatus.INVALID.getMessage());
    }

    /**
     * 订单创建后同步线索。同门店、同车主、同业务类型只保留一条线索，订单通过关系表逐笔关联。
     * 事务内锁定客户身份行，配合数据库唯一约束避免并发下单生成重复线索。
     */
    @Transactional(rollbackFor = Exception.class)
    public void syncOrderedLead(CarOrder order, DistUser customer) {
        if (order == null || order.getId() == null || order.getStoreId() == null || customer == null) {
            return;
        }
        if (leadOrderMapper == null) {
            throw new ServiceException("线索订单关系组件未配置");
        }
        requireActiveStore(order.getStoreId());
        if (leadOrderMapper.selectOne(new LambdaQueryWrapper<DistSalesLeadOrder>()
            .eq(DistSalesLeadOrder::getOrderType, order.getOrderType())
            .eq(DistSalesLeadOrder::getOrderId, order.getId())
            .last("limit 1")) != null) {
            return;
        }
        Long salesmanId = resolveOrderSalesman(order);
        String customerPhone = trim(customer.getPhone());
        Long customerUserId = order.getCustomerUserId() != null ? order.getCustomerUserId() : customer.getId();
        String orderType = StringUtils.hasText(order.getOrderType()) ? order.getOrderType() : BUSINESS_NEW_CAR;
        DistSalesLead openLead = leadMapper.selectForOrderUpdate(
            order.getStoreId(), orderType, customerUserId, customerPhone);
        LocalDateTime orderTime = order.getOrderPaidTime() != null ? order.getOrderPaidTime()
            : order.getCreateTime() != null
                ? LocalDateTime.ofInstant(order.getCreateTime().toInstant(), ZoneId.systemDefault())
                : LocalDateTime.now();
        if (openLead != null) {
            updateOrderedLead(openLead, order, customer, orderType, customerUserId, customerPhone, salesmanId, orderTime);
            notifyOrderedLead(openLead, order, customer, customerPhone, salesmanId);
            return;
        }
        DistSalesLead lead = new DistSalesLead();
        lead.setStoreId(order.getStoreId());
        lead.setBusinessType(orderType);
        lead.setCustomerUserId(customerUserId);
        lead.setCustomerName(resolveCustomerName(customer));
        // 下单用户的历史资料可能尚未补齐手机号；线索同步不能因此回滚已经创建的订单，
        // 保留空字符串作为快照值，待门店补录后再更新客户资料。
        lead.setCustomerPhone(customerPhone);
        lead.setSource(SalesLeadSource.ORDER);
        lead.setLeadLevel(SalesLeadLevel.A);
        lead.setLeadStatus(SalesLeadStatus.ORDERED);
        lead.setAssignedSalesmanId(salesmanId);
        lead.setAssignedAt(salesmanId == null ? null : LocalDateTime.now());
        lead.setLatestOrderAt(orderTime);
        try {
            leadMapper.insert(lead);
        } catch (DuplicateKeyException duplicateKeyException) {
            // 两个首次下单事务都未查到线索时，由永久去重键裁决唯一主线索。冲突后重新加锁，
            // 将当前订单追加到已提交的主线索，避免把可恢复的并发竞争暴露为下单失败。
            DistSalesLead concurrentLead = leadMapper.selectForOrderUpdate(
                order.getStoreId(), orderType, customerUserId, customerPhone);
            if (concurrentLead == null) {
                throw duplicateKeyException;
            }
            updateOrderedLead(concurrentLead, order, customer, orderType, customerUserId, customerPhone,
                salesmanId, orderTime);
            notifyOrderedLead(concurrentLead, order, customer, customerPhone, salesmanId);
            return;
        }
        insertOrderRelation(lead.getId(), orderType, order.getId(), orderTime);
        notifyOrderedLead(lead, order, customer, customerPhone, salesmanId);
    }

    /** 订单自动建立或更新线索后，同步发送一次已成交状态，避免该路径绕过人工状态接口而没有消息。 */
    private void notifyOrderedLead(DistSalesLead lead, CarOrder order, DistUser customer,
                                   String customerPhone, Long salesmanId) {
        if (lead == null) {
            return;
        }
        if (lead.getAssignedSalesmanId() == null && salesmanId != null) {
            lead.setAssignedSalesmanId(salesmanId);
        }
        lead.setCustomerUserId(order.getCustomerUserId() != null ? order.getCustomerUserId() : customer.getId());
        lead.setCustomerName(resolveCustomerName(customer));
        lead.setCustomerPhone(customerPhone);
        lead.setLeadStatus(SalesLeadStatus.ORDERED);
        notifyLeadStatusChanged(lead, SalesLeadStatus.ORDERED.getCode(), SalesLeadStatus.ORDERED.getMessage());
    }

    /**
     * 已存在的主线索在真实下单后统一更新快照和成交状态。仅真实订单允许改派负责人；
     * 当订单业务员不是当前门店的有效业务员时，salesmanId 为 null，条件 set 会保留原负责人。
     */
    private void updateOrderedLead(DistSalesLead lead, CarOrder order, DistUser customer, String orderType,
                                   Long customerUserId, String customerPhone, Long salesmanId,
                                   LocalDateTime orderTime) {
        if (leadMapper.update(null, new LambdaUpdateWrapper<DistSalesLead>()
            .eq(DistSalesLead::getId, lead.getId())
            .set(DistSalesLead::getBusinessType, orderType)
            .set(DistSalesLead::getCustomerUserId, customerUserId)
            .set(DistSalesLead::getCustomerName, resolveCustomerName(customer))
            .set(DistSalesLead::getCustomerPhone, customerPhone)
            .set(DistSalesLead::getLeadStatus, SalesLeadStatus.ORDERED)
            .set(DistSalesLead::getLeadLevel, SalesLeadLevel.A)
            .set(DistSalesLead::getLatestOrderAt, orderTime)
            .set(salesmanId != null, DistSalesLead::getAssignedSalesmanId, salesmanId)
            .set(salesmanId != null, DistSalesLead::getAssignedAt, LocalDateTime.now())) != 1) {
            throw new ServiceException("线索状态已变化，无法同步订单转化");
        }
        cancelPendingPlans(lead.getId(), order.getStoreId());
        insertOrderRelation(lead.getId(), orderType, order.getId(), orderTime);
    }

    private void insertOrderRelation(Long leadId, String orderType, Long orderId, LocalDateTime orderTime) {
        DistSalesLeadOrder relation = new DistSalesLeadOrder();
        relation.setLeadId(leadId);
        relation.setOrderType(orderType);
        relation.setOrderId(orderId);
        relation.setCreateTime(orderTime);
        leadOrderMapper.insertIgnore(relation);
    }

    private void cancelPendingPlans(Long leadId, Long storeId) {
        cancelPendingPlans(leadId, storeId, "客户已下单");
    }

    private void cancelPendingPlans(Long leadId, Long storeId, String reason) {
        List<DistSalesLeadPlan> pendingPlans = planMapper.selectList(new LambdaQueryWrapper<DistSalesLeadPlan>()
            .select(DistSalesLeadPlan::getId)
            .eq(DistSalesLeadPlan::getLeadId, leadId)
            .eq(DistSalesLeadPlan::getStoreId, storeId)
            .in(DistSalesLeadPlan::getPlanStatus, SalesLeadPlanStatus.PENDING, SalesLeadPlanStatus.OVERDUE));
        planMapper.update(null, new LambdaUpdateWrapper<DistSalesLeadPlan>()
            .eq(DistSalesLeadPlan::getLeadId, leadId)
            .eq(DistSalesLeadPlan::getStoreId, storeId)
            .in(DistSalesLeadPlan::getPlanStatus, SalesLeadPlanStatus.PENDING, SalesLeadPlanStatus.OVERDUE)
            .set(DistSalesLeadPlan::getPlanStatus, SalesLeadPlanStatus.CANCELLED)
            .set(DistSalesLeadPlan::getCancelledReason, reason));
        for (DistSalesLeadPlan plan : pendingPlans) {
            appendLeadOverdueProcessEvent(leadId, plan.getId(), "closed", reason);
        }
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
            throw new ServiceException("已成交或已流失线索不能继续跟进");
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

    /** 旧构造器不会装配通知服务，业务消息只能在运行时组件可用时作为事务提交后的附加能力发送。 */
    private void notifyLeadAssigned(DistSalesLead lead) {
        if (outboxService == null || lead == null || lead.getId() == null) {
            return;
        }
        String eventKey = lead.getAssignedSalesmanId() == null ? "lead-created" : "lead-assigned";
        appendLeadNotificationEvent(lead, eventKey, lead.getAssignedSalesmanId() == null ? "待分配" : "已分配给您");
    }

    private void notifyLeadStatusChanged(DistSalesLead lead, String statusCode, String statusLabel) {
        if (outboxService == null || lead == null || lead.getId() == null || !StringUtils.hasText(statusCode)) {
            return;
        }
        appendLeadNotificationEvent(lead, "lead-status:" + statusCode, statusLabel);
    }

    private void appendLeadNotificationEvent(DistSalesLead lead, String eventKey, String statusLabel) {
        outboxService.append("sales_lead", lead.getId(), SalesmanBusinessNotificationService.EVENT_LEAD_NOTIFICATION,
            SalesmanBusinessNotificationService.EVENT_LEAD_NOTIFICATION + ":" + lead.getId() + ":" + eventKey,
            Map.of("leadId", lead.getId(), "eventKey", eventKey, "statusLabel", statusLabel));
    }

    private void appendLeadPlanCreatedEvent(DistSalesLead lead, DistSalesLeadPlan plan) {
        if (outboxService == null || lead == null || plan == null || plan.getId() == null) {
            return;
        }
        appendLeadNotificationEvent(lead, "lead-plan-created:" + plan.getId(), "新跟进计划");
    }

    /** 定时扫描只记录业务事实，三端派发和失败重试统一交给 Outbox 消费器。 */
    public void appendFollowUpOverdueNotification(DistSalesLead lead, Long planId) {
        if (outboxService == null || lead == null || lead.getId() == null
            || lead.getAssignedSalesmanId() == null || planId == null) {
            return;
        }
        appendLeadNotificationEvent(lead, "lead-followup-overdue:" + planId, "跟进已逾期");
    }

    private void appendLeadOverdueProcessEvent(Long leadId, Long planId, String processStatus, String remark) {
        if (outboxService == null || leadId == null || planId == null) {
            return;
        }
        String outId = "lead-followup-overdue:" + planId;
        Map<String, Object> payload = new HashMap<>();
        payload.put("sceneCode", SCENE_LEAD);
        payload.put("outId", outId);
        payload.put("processStatus", processStatus);
        payload.put("remark", remark == null ? "" : remark);
        outboxService.append("sales_lead", leadId, DistMessageNotifyService.EVENT_BACKEND_SCENE_PROCESS,
            "lead-backend-process:" + planId + ":" + processStatus, payload);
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

    private SalesLeadFollowMethod parseFollowMethod(String method) {
        if (!StringUtils.hasText(method)) {
            return null;
        }
        SalesLeadFollowMethod result = SalesLeadFollowMethod.fromCode(trim(method));
        if (result == null) {
            throw new ServiceException("跟进方式不合法");
        }
        return result;
    }

    private DistUser resolveManualLeadCustomer(SalesLeadCreateDTO createDTO) {
        if (createDTO.getCustomerUserId() == null) {
            return null;
        }
        DistUser customer = distUserService.getById(createDTO.getCustomerUserId());
        if (!com.ruoyi.server.utils.DistUserIdentitySupport.hasOwnerIdentity(customer)
            || Boolean.TRUE.equals(customer.getStatus())) {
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

    private void validateNextPlan(LocalDateTime nextPlannedAt, String nextPlanContent, LocalDateTime followedAt) {
        if (nextPlannedAt == null && !StringUtils.hasText(nextPlanContent)) {
            return;
        }
        if (nextPlannedAt == null || !StringUtils.hasText(nextPlanContent)) {
            throw new ServiceException("下次跟进时间和计划内容必须同时填写");
        }
        if (!nextPlannedAt.isAfter(followedAt) || !nextPlannedAt.isAfter(LocalDateTime.now())) {
            throw new ServiceException("下次跟进时间必须晚于当前时间");
        }
    }

    /**
     * 将附件输入规范化为逗号分隔的 ObjectKey 后再写入日志表。
     *
     * <p>新客户端直接提交 ObjectKey；为兼容已经发布的客户端，仍接受旧的公开地址或预签名地址，
     * 但只从中解析对象键，绝不把地址本身持久化。这样历史客户端升级前也不会继续写入会过期的 URL。</p>
     */
    private String normalizeFollowAttachmentObjectKeys(Long salesmanId, String rawUrls) {
        String value = trimToNull(rawUrls);
        if (value == null) {
            return null;
        }
        String prefix = FOLLOW_ATTACHMENT_FOLDER + "/" + salesmanId + "/";
        LinkedHashSet<String> objectKeys = new LinkedHashSet<>();
        for (String attachment : Arrays.asList(value.split(","))) {
            String normalized = trimToNull(attachment);
            if (normalized == null) {
                continue;
            }
            String objectKey = normalized.startsWith(prefix)
                ? normalized
                : objectStorageService.resolvePublicObjectKey(normalized);
            if (!objectKey.startsWith(prefix)) {
                throw new ServiceException("附件不属于当前业务员，不能关联到线索记录");
            }
            objectKeys.add(objectKey);
        }
        if (objectKeys.isEmpty()) {
            return null;
        }
        if (objectKeys.size() > 3) {
            throw new ServiceException("单次跟进最多上传3个附件");
        }
        return String.join(",", objectKeys);
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

}
