package com.ruoyi.backend.service.impl;

import static org.apache.commons.lang3.StringUtils.trimToNull;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.DistAfterSaleCase;
import com.ruoyi.backend.entity.domain.DistAfterSaleCaseEvent;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.AfterSaleCaseCreateDTO;
import com.ruoyi.backend.entity.dto.AfterSaleCaseHandleDTO;
import com.ruoyi.backend.entity.dto.AfterSaleCaseQueryDTO;
import com.ruoyi.backend.entity.dto.AfterSaleMaintenanceCompleteDTO;
import com.ruoyi.backend.entity.dto.AfterSaleRescueCompleteDTO;
import com.ruoyi.backend.entity.vo.AfterSaleCaseEventVO;
import com.ruoyi.backend.entity.vo.AfterSaleCaseVO;
import com.ruoyi.backend.entity.vo.AfterSaleWorkbenchVO;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.DistAfterSaleCaseEventMapper;
import com.ruoyi.backend.mapper.DistAfterSaleCaseMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.backend.service.IAfterSaleCaseService;
import com.ruoyi.backend.service.BusinessOutboxService;
import com.ruoyi.backend.service.DepartmentTaskScopePolicy;
import com.ruoyi.backend.service.IDistMaintenanceOrderService;
import com.ruoyi.backend.service.IDistRescueOrderService;
import com.ruoyi.backend.service.DistMessageNotifyService;
import com.ruoyi.backend.service.SalesmanBusinessNotificationService;
import com.ruoyi.backend.service.VehicleMaintenancePlanService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/** 售后案件负责跨业务编排，具体维保、救援和配件订单仍由各自模块执行。 */
@Service
@RequiredArgsConstructor
public class AfterSaleCaseServiceImpl implements IAfterSaleCaseService {
    private static final int MAINTENANCE_REMINDER_THRESHOLD_KM = 1000;
    private static final String PENDING = "pending";
    private static final String ASSIGNED = "assigned";
    private static final String PROCESSING = "processing";
    private static final String WAITING_CUSTOMER = "waiting_customer";
    private static final String CLOSED = "closed";
    private static final String CANCELLED = "cancelled";

    private final DistAfterSaleCaseMapper caseMapper;
    private final DistAfterSaleCaseEventMapper eventMapper;
    private final IDistMaintenanceOrderService maintenanceOrderService;
    private final IDistRescueOrderService rescueOrderService;
    private final DistOrderMapper orderMapper;
    private final CarOrderInfoMapper orderInfoMapper;
    private final DistUserMapper userMapper;
    private final DepartmentTaskScopePolicy departmentTaskScopePolicy;
    private final DistMessageNotifyService distMessageNotifyService;
    private final BusinessOutboxService outboxService;
    private final VehicleMaintenancePlanService vehicleMaintenancePlanService;

    @Override
    public IPage<AfterSaleCaseVO> listCases(AfterSaleCaseQueryDTO queryDTO) {
        AfterSaleCaseQueryDTO query = queryDTO == null ? new AfterSaleCaseQueryDTO() : queryDTO;
        int pageNum = PageUtils.normalizePageNum(query.getPageNum());
        int pageSize = PageUtils.normalizePageSize(query.getPageSize(), 10, 50);
        LambdaQueryWrapper<DistAfterSaleCase> wrapper = new LambdaQueryWrapper<DistAfterSaleCase>()
            .eq(StringUtils.hasText(query.getCaseType()), DistAfterSaleCase::getCaseType, query.getCaseType())
            .eq(StringUtils.hasText(query.getCaseStatus()), DistAfterSaleCase::getCaseStatus, query.getCaseStatus())
            .eq(StringUtils.hasText(query.getPriority()), DistAfterSaleCase::getPriority, query.getPriority())
            .orderByDesc(DistAfterSaleCase::getUpdateTime);
        applyAfterSaleScope(wrapper);
        IPage<DistAfterSaleCase> page = caseMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        Page<AfterSaleCaseVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        // 客户名称是列表展示字段。按本页案件的客户编号批量查询，避免分页记录逐条读取 dist_user。
        Map<Long, DistUser> customersById = listCaseCustomers(page.getRecords());
        result.setRecords(page.getRecords().stream()
            .map(item -> toVo(item, false, customersById.get(item.getUserId())))
            .collect(Collectors.toList()));
        return result;
    }

    @Override
    public AfterSaleCaseVO getCase(Long caseId) { return toVo(requireAccessibleCase(caseId), true); }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createCase(AfterSaleCaseCreateDTO createDTO) {
        validateCaseType(createDTO.getCaseType());
        validateWarrantyEligibility(createDTO);
        DistAfterSaleCase caseEntity = new DistAfterSaleCase();
        BeanUtils.copyProperties(createDTO, caseEntity);
        caseEntity.setCaseNo(generateCaseNo());
        caseEntity.setCaseType(createDTO.getCaseType().trim().toLowerCase());
        caseEntity.setSourceOrderType(trimToNull(createDTO.getSourceOrderType()));
        caseEntity.setTitle(createDTO.getTitle().trim());
        caseEntity.setContent(createDTO.getContent().trim());
        caseEntity.setPriority(normalizePriority(createDTO.getPriority()));
        caseEntity.setCaseStatus(PENDING);
        caseEntity.setSlaDueTime(createDTO.getSlaDueTime() == null ? LocalDateTime.now().plusHours(24) : createDTO.getSlaDueTime());
        caseEntity.setCreateBy(SecurityUtils.getUsername());
        caseMapper.insert(caseEntity);
        appendEvent(caseEntity.getId(), "create", null, PENDING, "创建售后案件：" + caseEntity.getContent());
        // 售后案件没有直接记录业务员，只有关联购车订单时才能按下单归属准确通知业务员。
        appendAfterSaleNotification(caseEntity, "created", "已创建", false);
        return caseEntity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handleCase(AfterSaleCaseHandleDTO handleDTO) {
        DistAfterSaleCase caseEntity = requireAccessibleCase(handleDTO.getCaseId());
        String target = handleDTO.getTargetStatus().trim().toLowerCase();
        if (!canTransition(caseEntity.getCaseStatus(), target)) throw new ServiceException("当前售后案件不能流转到目标状态");
        if (CLOSED.equals(target)) {
            validateLinkedSourceCompleted(caseEntity);
        }
        String previous = caseEntity.getCaseStatus();
        boolean needsAutoAssignment = (ASSIGNED.equals(target) || PROCESSING.equals(target))
            && caseEntity.getHandlerSysUserId() == null && handleDTO.getHandlerSysUserId() == null;
        Long targetHandlerId = handleDTO.getHandlerSysUserId() != null
            ? handleDTO.getHandlerSysUserId() : (needsAutoAssignment ? SecurityUtils.getUserId() : null);
        String targetHandlerName = StringUtils.hasText(handleDTO.getHandlerName())
            ? trimToNull(handleDTO.getHandlerName()) : (needsAutoAssignment ? SecurityUtils.getUsername() : null);
        LambdaUpdateWrapper<DistAfterSaleCase> update = new LambdaUpdateWrapper<DistAfterSaleCase>()
            .eq(DistAfterSaleCase::getId, caseEntity.getId())
            .eq(DistAfterSaleCase::getCaseStatus, previous)
            .set(DistAfterSaleCase::getCaseStatus, target)
            .set(DistAfterSaleCase::getUpdateBy, SecurityUtils.getUsername())
            // 首次受理没有指定转派对象时，必须绑定当前操作人；仅保存姓名会破坏后续的数据权限范围。
            .set(targetHandlerId != null, DistAfterSaleCase::getHandlerSysUserId, targetHandlerId)
            .set(targetHandlerName != null, DistAfterSaleCase::getHandlerName, targetHandlerName)
            .set(CLOSED.equals(target) || CANCELLED.equals(target), DistAfterSaleCase::getClosedTime, LocalDateTime.now());
        if (caseMapper.update(null, update) != 1) {
            throw new ServiceException("售后案件状态已变化，请刷新后重试");
        }
        if (CANCELLED.equals(target)) {
            cancelLinkedSource(caseEntity, handleDTO.getContent().trim());
        }
        completeEarlierAfterSaleNotifications(caseEntity, "售后案件已流转至" + afterSaleStatusLabel(target));
        appendEvent(caseEntity.getId(), "status", previous, target, handleDTO.getContent().trim());
        appendAfterSaleNotification(caseEntity, target, afterSaleStatusLabel(target),
            WAITING_CUSTOMER.equals(target) || CLOSED.equals(target) || CANCELLED.equals(target));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completeMaintenance(AfterSaleMaintenanceCompleteDTO completeDTO) {
        if (completeDTO.getNextMaintenanceMileageKm() != null
            && completeDTO.getNextMaintenanceMileageKm() <= completeDTO.getMileageKm()) {
            throw new ServiceException("下次建议保养里程必须大于当前里程");
        }
        DistMaintenanceOrder maintenance = maintenanceOrderService.getById(completeDTO.getMaintenanceOrderId());
        if (maintenance == null || "1".equals(maintenance.getDelFlag())) throw new ServiceException("维保工单不存在");
        if (!"2".equals(maintenance.getOrderStatus())) {
            // 与维保订单状态机保持一致：已接单但尚未开始服务的工单不能直接形成完工里程事实。
            throw new ServiceException("仅服务中的维保工单可以完工");
        }
        // 维保预约创建时已经冻结服务车辆。历史上无法唯一回填车辆的工单保持为空，必须先人工确认，
        // 不能再接受完工请求临时传入任意同车主订单，否则多车用户会发生串车回写。
        if (maintenance.getCarOrderId() == null || maintenance.getVehicleId() == null) {
            throw new ServiceException("维保工单未绑定服务车辆，请先联系售后确认车辆");
        }
        if (!Objects.equals(maintenance.getCarOrderId(), completeDTO.getCarOrderId())) {
            throw new ServiceException("完工车辆与预约车辆不一致");
        }
        CarOrder order = orderMapper.selectById(maintenance.getCarOrderId());
        if (order == null || !sameOwner(maintenance.getUserId(), order)) throw new ServiceException("维保工单与购车订单不属于同一车主");
        CarOrderInfo info = orderInfoMapper.selectById(order.getId());
        if (info == null) throw new ServiceException("购车订单车辆档案不存在");
        if (!Objects.equals(maintenance.getVehicleId(), info.getVehicleId())) {
            throw new ServiceException("预约车辆与当前车辆档案不一致，请先核对车辆绑定");
        }
        Integer previousMileageKm = info.getMileageKm();
        if (previousMileageKm != null && completeDTO.getMileageKm() < previousMileageKm) {
            throw new ServiceException("维保完工里程不能小于车辆当前登记里程，如需纠错请先走里程纠正流程");
        }
        Integer previousMaintenanceRemainingKm = info.getMaintenanceRemainingKm();
        LambdaUpdateWrapper<CarOrderInfo> orderInfoUpdate = new LambdaUpdateWrapper<CarOrderInfo>()
            .eq(CarOrderInfo::getOrderId, info.getOrderId())
            .set(CarOrderInfo::getMileageKm, completeDTO.getMileageKm())
            .set(CarOrderInfo::getMileageUpdateTime, LocalDateTime.now())
            .set(CarOrderInfo::getMileageSource, "maintenance")
            .set(CarOrderInfo::getMaintenanceRemainingKm, completeDTO.getNextMaintenanceMileageKm() == null
                ? null : completeDTO.getNextMaintenanceMileageKm() - completeDTO.getMileageKm());
        if (previousMileageKm == null) {
            orderInfoUpdate.isNull(CarOrderInfo::getMileageKm);
        } else {
            orderInfoUpdate.eq(CarOrderInfo::getMileageKm, previousMileageKm);
        }
        if (previousMaintenanceRemainingKm == null) {
            orderInfoUpdate.isNull(CarOrderInfo::getMaintenanceRemainingKm);
        } else {
            orderInfoUpdate.eq(CarOrderInfo::getMaintenanceRemainingKm, previousMaintenanceRemainingKm);
        }
        if (orderInfoMapper.update(null, orderInfoUpdate) != 1) {
            throw new ServiceException("车辆里程已被其他操作更新，请刷新后重试");
        }
        // 维保工单记录仍是本次里程的事实来源；计划服务只负责结束当前周期并生成下一周期目标。
        vehicleMaintenancePlanService.completeMaintenance(order.getId(), completeDTO.getMileageKm(),
            completeDTO.getNextMaintenanceMileageKm());
        maintenanceOrderService.completeFromAfterSale(maintenance.getId());

        DistAfterSaleCase caseEntity = findOrCreateSourceCase("maintenance", maintenance.getId(), order.getId(), maintenance.getUserId(),
            "上门维保工单 " + maintenance.getOrderNo(), "维保服务已完工，已回写保养提醒里程");
        String previous = caseEntity.getCaseStatus();
        if (caseMapper.update(null, new LambdaUpdateWrapper<DistAfterSaleCase>()
            .eq(DistAfterSaleCase::getId, caseEntity.getId())
            .eq(DistAfterSaleCase::getCaseStatus, previous)
            .set(DistAfterSaleCase::getCaseStatus, WAITING_CUSTOMER)
            .set(DistAfterSaleCase::getUpdateBy, SecurityUtils.getUsername())) != 1) {
            throw new ServiceException("售后案件状态已变化，请刷新后重试");
        }
        appendEvent(caseEntity.getId(), "maintenance_complete", previous, WAITING_CUSTOMER,
            StringUtils.hasText(completeDTO.getContent()) ? completeDTO.getContent().trim() : "维保完工，等待客户评价确认");
        completeEarlierAfterSaleNotifications(caseEntity, "维保工单已完工，等待客户确认");
        appendAfterSaleNotification(caseEntity, "maintenance-completed", afterSaleStatusLabel(WAITING_CUSTOMER), true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completeRescue(AfterSaleRescueCompleteDTO completeDTO) {
        DistRescueOrder rescue = rescueOrderService.getById(completeDTO.getRescueOrderId());
        if (rescue == null || !"0".equals(rescue.getDelFlag())) {
            throw new ServiceException("救援订单不存在");
        }
        rescueOrderService.completeFromAfterSale(rescue.getId(), SecurityUtils.getUsername());

        DistAfterSaleCase caseEntity = findOrCreateSourceCase("rescue", rescue.getId(), null, rescue.getUserId(),
            "道路救援订单 " + rescue.getOrderNo(), "道路救援已完工，等待客户确认");
        String previous = caseEntity.getCaseStatus();
        if (caseMapper.update(null, new LambdaUpdateWrapper<DistAfterSaleCase>()
            .eq(DistAfterSaleCase::getId, caseEntity.getId())
            .eq(DistAfterSaleCase::getCaseStatus, previous)
            .set(DistAfterSaleCase::getCaseStatus, WAITING_CUSTOMER)
            .set(DistAfterSaleCase::getUpdateBy, SecurityUtils.getUsername())) != 1) {
            throw new ServiceException("售后案件状态已变化，请刷新后重试");
        }
        appendEvent(caseEntity.getId(), "rescue_complete", previous, WAITING_CUSTOMER,
            StringUtils.hasText(completeDTO.getContent()) ? completeDTO.getContent().trim() : "道路救援完工，等待客户确认");
        completeEarlierAfterSaleNotifications(caseEntity, "道路救援已完工，等待客户确认");
        appendAfterSaleNotification(caseEntity, "rescue-completed", afterSaleStatusLabel(WAITING_CUSTOMER), true);
    }

    /**
     * Only the active after-sale phase remains a backend task. Historical phase rows are completed before the next
     * phase notification is published, so a case moving from assignment to processing does not leave two active tasks.
     */
    private void completeEarlierAfterSaleNotifications(DistAfterSaleCase caseEntity, String remark) {
        appendBackendProcessEvent(caseEntity, "after-sale-created:" + caseEntity.getId(), null, "completed", remark);
        appendBackendProcessEvent(caseEntity, null, "after-sale-status:" + caseEntity.getId() + ":",
            "completed", remark);
    }

    private void appendBackendProcessEvent(DistAfterSaleCase caseEntity, String outId, String outIdPrefix,
                                           String processStatus, String remark) {
        java.util.Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("sceneCode", "after_sale");
        if (outId != null) {
            payload.put("outId", outId);
        }
        if (outIdPrefix != null) {
            payload.put("outIdPrefix", outIdPrefix);
        }
        payload.put("processStatus", processStatus);
        payload.put("remark", remark == null ? "" : remark);
        String key = "after-sale-backend-process:" + (outId == null ? outIdPrefix : outId) + ":" + processStatus;
        outboxService.append("after_sale_case", caseEntity.getId(),
            DistMessageNotifyService.EVENT_BACKEND_SCENE_PROCESS, key, payload);
    }

    /**
     * Creates the notification event in the business transaction. Terminal phases are closed only after an outbox
     * consumer successfully publishes them, preventing an asynchronous send from recreating a completed task.
     */
    private void appendAfterSaleNotification(DistAfterSaleCase caseEntity, String eventCode, String statusLabel,
                                             boolean autoComplete) {
        Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("afterSaleCaseId", caseEntity.getId());
        payload.put("eventCode", eventCode);
        payload.put("statusLabel", statusLabel);
        payload.put("autoComplete", autoComplete);
        outboxService.append("after_sale_case", caseEntity.getId(),
            SalesmanBusinessNotificationService.EVENT_AFTER_SALE_NOTIFICATION,
            SalesmanBusinessNotificationService.EVENT_AFTER_SALE_NOTIFICATION + ":" + caseEntity.getId() + ":" + eventCode,
            payload);
    }

    private String afterSaleStatusLabel(String status) {
        return switch (status) {
            case PENDING -> "待受理";
            case ASSIGNED -> "已分配";
            case PROCESSING -> "处理中";
            case WAITING_CUSTOMER -> "待客户确认";
            case CLOSED -> "已关闭";
            case CANCELLED -> "已取消";
            default -> status;
        };
    }

    @Override
    public AfterSaleWorkbenchVO getWorkbench() {
        AfterSaleWorkbenchVO vo = new AfterSaleWorkbenchVO();
        // 工作台与案件列表必须使用同一数据范围。此前统计直接查全表，会导致专员看到其他部门的待办数量。
        vo.setPendingCount(countWorkbenchCases(new LambdaQueryWrapper<DistAfterSaleCase>()
            .eq(DistAfterSaleCase::getCaseStatus, PENDING)));
        vo.setProcessingCount(countWorkbenchCases(new LambdaQueryWrapper<DistAfterSaleCase>()
            .in(DistAfterSaleCase::getCaseStatus, ASSIGNED, PROCESSING)));
        vo.setWaitingCustomerCount(countWorkbenchCases(new LambdaQueryWrapper<DistAfterSaleCase>()
            .eq(DistAfterSaleCase::getCaseStatus, WAITING_CUSTOMER)));
        vo.setOverdueCount(countWorkbenchCases(new LambdaQueryWrapper<DistAfterSaleCase>()
            .lt(DistAfterSaleCase::getSlaDueTime, LocalDateTime.now())
            .notIn(DistAfterSaleCase::getCaseStatus, CLOSED, CANCELLED)));
        vo.setComplaintCount(countWorkbenchCases(new LambdaQueryWrapper<DistAfterSaleCase>()
            .eq(DistAfterSaleCase::getCaseType, "complaint")
            .notIn(DistAfterSaleCase::getCaseStatus, CLOSED, CANCELLED)));
        vo.setMaintenanceFollowupCount(countWorkbenchCases(new LambdaQueryWrapper<DistAfterSaleCase>()
            .eq(DistAfterSaleCase::getCaseType, "maintenance")
            .eq(DistAfterSaleCase::getCaseStatus, WAITING_CUSTOMER)));
        vo.setRescueFollowupCount(countWorkbenchCases(new LambdaQueryWrapper<DistAfterSaleCase>()
            .eq(DistAfterSaleCase::getCaseType, "rescue")
            .eq(DistAfterSaleCase::getCaseStatus, WAITING_CUSTOMER)));
        vo.setAccessoryFulfillmentCount(countWorkbenchCases(new LambdaQueryWrapper<DistAfterSaleCase>()
            .eq(DistAfterSaleCase::getCaseType, "accessory")
            .notIn(DistAfterSaleCase::getCaseStatus, CLOSED, CANCELLED)));
        vo.setMaintenanceReminderCount(countMaintenanceReminders());
        return vo;
    }

    private long countWorkbenchCases(LambdaQueryWrapper<DistAfterSaleCase> wrapper) {
        applyAfterSaleScope(wrapper);
        return caseMapper.selectCount(wrapper);
    }

    /**
     * 保养提醒由车辆档案中的剩余保养里程驱动，而不是虚构一个到期日期。
     * 为了与售后案件保持一致，先按当前部门可见的购车订单限定车辆范围，再统计阈值内车辆。
     */
    private long countMaintenanceReminders() {
        List<Long> handlerIds = scopedHandlerIds();
        LambdaQueryWrapper<CarOrderInfo> infoQuery = new LambdaQueryWrapper<CarOrderInfo>()
            .isNotNull(CarOrderInfo::getMaintenanceRemainingKm)
            .le(CarOrderInfo::getMaintenanceRemainingKm, MAINTENANCE_REMINDER_THRESHOLD_KM);
        if (handlerIds == null) {
            return orderInfoMapper.selectCount(infoQuery);
        }
        if (handlerIds.isEmpty()) {
            return 0L;
        }
        DepartmentTaskScopePolicy.Scope scope = DepartmentTaskScopePolicy.resolveCurrent();
        List<Long> orderIds = orderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
                .select(CarOrder::getId)
                .and(order -> order.in(CarOrder::getHandlerSysUserId, handlerIds)
                    .or(scope.includeUnassigned(), empty -> empty.isNull(CarOrder::getHandlerSysUserId))))
            .stream().map(CarOrder::getId).collect(Collectors.toList());
        if (orderIds.isEmpty()) {
            return 0L;
        }
        return orderInfoMapper.selectCount(infoQuery.in(CarOrderInfo::getOrderId, orderIds));
    }

    private DistAfterSaleCase findOrCreateSourceCase(String sourceType, Long sourceId, Long carOrderId, Long userId, String title, String content) {
        DistAfterSaleCase result = caseMapper.selectOne(new LambdaQueryWrapper<DistAfterSaleCase>().eq(DistAfterSaleCase::getSourceOrderType, sourceType).eq(DistAfterSaleCase::getSourceOrderId, sourceId).last("limit 1"));
        if (result != null) return result;
        result = new DistAfterSaleCase();
        result.setCaseNo(generateCaseNo()); result.setCaseType(sourceType); result.setSourceOrderType(sourceType); result.setSourceOrderId(sourceId); result.setCarOrderId(carOrderId); result.setUserId(userId); result.setTitle(title); result.setContent(content); result.setPriority("normal"); result.setCaseStatus(PROCESSING); result.setSlaDueTime(LocalDateTime.now().plusHours(24)); result.setCreateBy(SecurityUtils.getUsername());
        try {
            caseMapper.insert(result);
        } catch (DuplicateKeyException exception) {
            // 唯一索引由并发请求中的另一事务占用时，复用其创建的案件，而不是再生成重复案件。
            result = caseMapper.selectOne(new LambdaQueryWrapper<DistAfterSaleCase>()
                .eq(DistAfterSaleCase::getSourceOrderType, sourceType)
                .eq(DistAfterSaleCase::getSourceOrderId, sourceId)
                .last("limit 1"));
            if (result == null) {
                throw exception;
            }
            return result;
        }
        appendEvent(result.getId(), "source_link", null, PROCESSING, "关联已有" + sourceType + "执行工单");
        return result;
    }

    private boolean sameOwner(Long maintenanceUserId, CarOrder order) { return maintenanceUserId != null && (maintenanceUserId.equals(order.getCustomerUserId()) || maintenanceUserId.equals(order.getUserId())); }

    /** 关联执行单未完工时不能提前关闭售后案件，避免两个业务状态相互矛盾。 */
    private void validateLinkedSourceCompleted(DistAfterSaleCase caseEntity) {
        String sourceType = normalizeSourceType(caseEntity.getSourceOrderType());
        if (sourceType == null) {
            return;
        }
        Long sourceId = caseEntity.getSourceOrderId();
        if (sourceId == null) {
            throw new ServiceException("售后案件缺少关联执行单，不能关闭");
        }
        if ("maintenance".equals(sourceType)) {
            DistMaintenanceOrder order = maintenanceOrderService.getById(sourceId);
            if (order == null || !maintenanceOrderService.isCompletedStatus(order.getOrderStatus())) {
                throw new ServiceException("关联维保订单尚未完工，不能关闭售后案件");
            }
        } else if ("rescue".equals(sourceType)) {
            DistRescueOrder order = rescueOrderService.getById(sourceId);
            if (order == null || !rescueOrderService.isCompletedStatus(order.getOrderStatus())) {
                throw new ServiceException("关联救援订单尚未完工，不能关闭售后案件");
            }
        }
    }

    /** 案件取消与关联执行单处于同一事务，任一侧失败都会整体回滚。 */
    private void cancelLinkedSource(DistAfterSaleCase caseEntity, String reason) {
        String sourceType = normalizeSourceType(caseEntity.getSourceOrderType());
        if (sourceType == null) {
            return;
        }
        Long sourceId = caseEntity.getSourceOrderId();
        if (sourceId == null) {
            throw new ServiceException("售后案件缺少关联执行单，不能取消");
        }
        if ("maintenance".equals(sourceType)) {
            maintenanceOrderService.cancelFromAfterSale(sourceId, reason);
        } else if ("rescue".equals(sourceType)) {
            rescueOrderService.cancelFromAfterSale(sourceId, reason);
        }
    }

    private String normalizeSourceType(String sourceType) {
        String normalized = trimToNull(sourceType);
        if (normalized == null) {
            return null;
        }
        normalized = normalized.toLowerCase();
        return Set.of("maintenance", "rescue").contains(normalized) ? normalized : null;
    }
    /**
     * 质保案件必须关联已交付且仍在保的订单车辆。仅把案件类型标记为 warranty
     * 并不代表存在质保资格，因此这里在落库前统一阻断无效申请。
     */
    private void validateWarrantyEligibility(AfterSaleCaseCreateDTO createDTO) {
        if (!"warranty".equalsIgnoreCase(createDTO.getCaseType() == null ? null : createDTO.getCaseType().trim())) {
            return;
        }
        if (createDTO.getCarOrderId() == null) {
            throw new ServiceException("质保案件必须关联购车订单");
        }
        CarOrder order = orderMapper.selectById(createDTO.getCarOrderId());
        if (order == null || !sameOwner(createDTO.getUserId(), order)) {
            throw new ServiceException("购车订单不存在或不属于当前车主");
        }
        CarOrderInfo info = orderInfoMapper.selectById(order.getId());
        if (order.getDeliveredTime() == null || info == null || info.getWarrantyYears() == null
            || info.getWarrantyYears() <= 0 || info.getWarrantyStartDate() == null || info.getWarrantyEndDate() == null) {
            throw new ServiceException("该车辆尚未启用整车质保，不能创建质保案件");
        }
        if (info.getWarrantyEndDate().isBefore(LocalDate.now())) {
            throw new ServiceException("该车辆整车质保已到期，不能创建质保案件");
        }
    }
    private boolean canTransition(String current, String target) { Map<String, Set<String>> map = Map.of(PENDING, Set.of(ASSIGNED, PROCESSING, CANCELLED), ASSIGNED, Set.of(PROCESSING, CANCELLED), PROCESSING, Set.of(WAITING_CUSTOMER, CLOSED, CANCELLED), WAITING_CUSTOMER, Set.of(PROCESSING, CLOSED)); return map.getOrDefault(current, Collections.emptySet()).contains(target); }
    private String normalizePriority(String priority) { return priority != null && Set.of("low", "normal", "high", "urgent").contains(priority) ? priority : "normal"; }
    private void validateCaseType(String type) { if (!Set.of("maintenance", "rescue", "accessory", "warranty", "complaint", "other").contains(type == null ? null : type.trim().toLowerCase())) throw new ServiceException("售后案件类型不合法"); }
    private DistAfterSaleCase requireCase(Long id) { DistAfterSaleCase result = caseMapper.selectById(id); if (result == null) throw new ServiceException("售后案件不存在"); return result; }

    /** 售后案件的列表和详情使用同一范围，专员可见本人及待领取工单，主管仅可见本部门已分派工单。 */
    private DistAfterSaleCase requireAccessibleCase(Long id) {
        DistAfterSaleCase result = requireCase(id);
        if (!departmentTaskScopePolicy.canAccessCurrentHandler(result.getHandlerSysUserId())) {
            throw new ServiceException("无权访问该售后案件");
        }
        return result;
    }

    private void applyAfterSaleScope(LambdaQueryWrapper<DistAfterSaleCase> wrapper) {
        DepartmentTaskScopePolicy.Scope scope = DepartmentTaskScopePolicy.resolveCurrent();
        List<Long> handlerIds = scopedHandlerIds();
        if (handlerIds == null) return;
        if (handlerIds.isEmpty()) { wrapper.apply("1 = 0"); return; }
        wrapper.and(item -> item.in(DistAfterSaleCase::getHandlerSysUserId, handlerIds)
            .or(scope.includeUnassigned(), empty -> empty.isNull(DistAfterSaleCase::getHandlerSysUserId)));
    }

    private List<Long> scopedHandlerIds() {
        return departmentTaskScopePolicy.resolveCurrentHandlerIds();
    }
    private void appendEvent(Long caseId, String eventType, String fromStatus, String toStatus, String content) { DistAfterSaleCaseEvent event = new DistAfterSaleCaseEvent(); event.setCaseId(caseId); event.setEventType(eventType); event.setFromStatus(fromStatus); event.setToStatus(toStatus); event.setEventContent(content); event.setOperatorName(SecurityUtils.getUsername()); event.setCreateBy(SecurityUtils.getUsername()); eventMapper.insert(event); }

    /**
     * 批量查询售后案件列表对应的客户。
     *
     * <p>客户不存在时返回空映射，由转换逻辑按原有口径输出空客户名称；这里不提前报错，
     * 避免历史案件因关联用户已清理而无法继续查看。</p>
     */
    private Map<Long, DistUser> listCaseCustomers(List<DistAfterSaleCase> cases) {
        Set<Long> customerIds = cases.stream()
            .map(DistAfterSaleCase::getUserId)
            .filter(java.util.Objects::nonNull)
            .collect(Collectors.toSet());
        if (customerIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return userMapper.selectList(new LambdaQueryWrapper<DistUser>().in(DistUser::getId, customerIds))
            .stream()
            .filter(item -> item.getId() != null)
            .collect(Collectors.toMap(DistUser::getId, item -> item, (left, right) -> left));
    }

    private AfterSaleCaseVO toVo(DistAfterSaleCase source, boolean details) {
        DistUser customer = source.getUserId() == null ? null : userMapper.selectById(source.getUserId());
        return toVo(source, details, customer);
    }

    private AfterSaleCaseVO toVo(DistAfterSaleCase source, boolean details, DistUser customer) {
        AfterSaleCaseVO target = new AfterSaleCaseVO();
        BeanUtils.copyProperties(source, target);
        target.setCustomerName(customer == null ? null
            : (StringUtils.hasText(customer.getRealName()) ? customer.getRealName() : customer.getUsername()));
        if (details) {
            target.setEvents(eventMapper.selectList(new LambdaQueryWrapper<DistAfterSaleCaseEvent>()
                    .eq(DistAfterSaleCaseEvent::getCaseId, source.getId())
                    .orderByDesc(DistAfterSaleCaseEvent::getId))
                .stream()
                .map(this::toEventVo)
                .collect(Collectors.toList()));
        }
        return target;
    }

    private AfterSaleCaseEventVO toEventVo(DistAfterSaleCaseEvent source) {
        AfterSaleCaseEventVO target = new AfterSaleCaseEventVO();
        BeanUtils.copyProperties(source, target);
        return target;
    }
    private String generateCaseNo() { return "AS" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS")) + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(); }
}
