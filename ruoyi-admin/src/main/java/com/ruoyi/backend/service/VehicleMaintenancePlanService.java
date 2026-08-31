package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.BusinessOutbox;
import com.ruoyi.backend.entity.domain.CarMaintenancePlan;
import com.ruoyi.backend.entity.domain.CarMaintenancePlanEvent;
import com.ruoyi.backend.entity.domain.CarMaintenanceRule;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.dto.CarMaintenanceManualReminderDTO;
import com.ruoyi.backend.entity.dto.CarMaintenanceMileageUpdateDTO;
import com.ruoyi.backend.entity.dto.CarMaintenancePlanQueryDTO;
import com.ruoyi.backend.entity.dto.CarMaintenancePlanUpdateDTO;
import com.ruoyi.backend.entity.dto.CarMaintenanceRuleSaveDTO;
import com.ruoyi.backend.entity.dto.DistMessageNotifyDispatchDTO;
import com.ruoyi.backend.entity.vo.AppVehicleMaintenancePlanVO;
import com.ruoyi.backend.entity.vo.CarMaintenancePlanVO;
import com.ruoyi.backend.entity.vo.CarMaintenanceReminderRecordVO;
import com.ruoyi.backend.entity.vo.CarMaintenanceRuleVO;
import com.ruoyi.backend.entity.vo.DistMessageNotifyDispatchVO;
import com.ruoyi.backend.mapper.CarMaintenancePlanEventMapper;
import com.ruoyi.backend.mapper.CarMaintenancePlanMapper;
import com.ruoyi.backend.mapper.CarMaintenanceRuleMapper;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DuplicateKeyException;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 用户车辆保养计划业务服务。
 *
 * <p>当前里程只写入 {@code car_order_info}，计划表只保存规则快照、当前周期和目标里程。
 * 所有可能触发客户消息的状态变更先和业务数据同事务写入 Outbox，外部渠道失败不会回滚里程事实。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VehicleMaintenancePlanService {

    public static final String EVENT_NOTIFICATION = "VEHICLE_MAINTENANCE_NOTIFICATION";
    public static final String SCENE_CODE = "vehicle_maintenance_due";
    private static final int DEFAULT_THRESHOLD_KM = 500;

    private final CarMaintenancePlanMapper planMapper;
    private final CarMaintenanceRuleMapper ruleMapper;
    private final CarMaintenancePlanEventMapper eventMapper;
    private final CarOrderInfoMapper orderInfoMapper;
    private final DistOrderMapper orderMapper;
    private final BusinessOutboxService outboxService;
    private final DistMessageNotifyService messageNotifyService;
    private final ObjectMapper objectMapper;

    /** 代理端收件箱为可选旁路能力，缺少该 Bean 时不影响车主提醒主链路。 */
    @Autowired(required = false)
    private AgentNotificationService agentNotificationService;

    public IPage<CarMaintenancePlanVO> listPlans(CarMaintenancePlanQueryDTO queryDTO) {
        CarMaintenancePlanQueryDTO query = queryDTO == null ? new CarMaintenancePlanQueryDTO() : queryDTO;
        int current = PageUtils.normalizePageNum(query.getPageNum());
        int size = PageUtils.normalizePageSize(query.getPageSize(), 10, 100);
        query.setKeyword(StringUtils.trimToNull(query.getKeyword()));
        query.setPlanStatus(StringUtils.trimToNull(query.getPlanStatus()));
        return planMapper.selectManagePage(new Page<>(current, size), query);
    }

    public CarMaintenancePlanVO getPlan(Long id) {
        CarMaintenancePlanVO plan = planMapper.selectManageDetail(id);
        if (plan == null) {
            throw new ServiceException("车辆保养计划不存在");
        }
        return plan;
    }

    public IPage<CarMaintenancePlanEvent> listEvents(Long planId, Integer pageNum, Integer pageSize) {
        requirePlan(planId);
        int current = PageUtils.normalizePageNum(pageNum);
        int size = PageUtils.normalizePageSize(pageSize, 20, 100);
        return eventMapper.selectPage(new Page<>(current, size), new LambdaQueryWrapper<CarMaintenancePlanEvent>()
            .eq(CarMaintenancePlanEvent::getPlanId, planId)
            .orderByDesc(CarMaintenancePlanEvent::getCreateTime)
            .orderByDesc(CarMaintenancePlanEvent::getId));
    }

    public IPage<CarMaintenanceReminderRecordVO> listReminderEvents(Integer pageNum, Integer pageSize) {
        int current = PageUtils.normalizePageNum(pageNum);
        int size = PageUtils.normalizePageSize(pageSize, 20, 100);
        return planMapper.selectReminderRecordPage(new Page<>(current, size));
    }

    public IPage<CarMaintenanceRuleVO> listRules(Integer pageNum, Integer pageSize, String keyword, Boolean enabled) {
        int current = PageUtils.normalizePageNum(pageNum);
        int size = PageUtils.normalizePageSize(pageSize, 10, 100);
        return ruleMapper.selectManagePage(new Page<>(current, size), StringUtils.trimToNull(keyword), enabled);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveRule(CarMaintenanceRuleSaveDTO dto) {
        CarMaintenanceRule duplicated = ruleMapper.selectOne(new LambdaQueryWrapper<CarMaintenanceRule>()
            .eq(CarMaintenanceRule::getVariantId, dto.getVariantId())
            .ne(dto.getId() != null, CarMaintenanceRule::getId, dto.getId())
            .last("LIMIT 1"));
        if (duplicated != null) {
            throw new ServiceException("该车型版本已经配置保养规则");
        }
        CarMaintenanceRule rule = dto.getId() == null ? new CarMaintenanceRule() : ruleMapper.selectById(dto.getId());
        if (rule == null) {
            throw new ServiceException("厂家保养规则不存在");
        }
        boolean adding = rule.getId() == null;
        rule.setVariantId(dto.getVariantId());
        rule.setFirstMaintenanceMileageKm(dto.getFirstMaintenanceMileageKm());
        rule.setRegularIntervalKm(dto.getRegularIntervalKm());
        rule.setEnabled(!Boolean.FALSE.equals(dto.getEnabled()));
        rule.setRemark(StringUtils.trimToNull(dto.getRemark()));
        rule.setRuleVersion(adding ? 1 : (rule.getRuleVersion() == null ? 1 : rule.getRuleVersion() + 1));
        if (adding) {
            rule.setCreateBy(currentUsername());
            ruleMapper.insert(rule);
        } else {
            rule.setUpdateBy(currentUsername());
            ruleMapper.updateById(rule);
        }
        // 规则版本只影响后续生成或人工重新套用的计划，绝不静默改变已生效车辆。
        return rule.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public CarMaintenancePlanVO updateMileage(Long planId, CarMaintenanceMileageUpdateDTO dto) {
        CarMaintenancePlan plan = lockAndCheckVersion(planId, dto.getVersion());
        CarOrderInfo info = requireOrderInfo(plan.getOrderId());
        Integer beforeMileage = info.getMileageKm();
        boolean correction = Boolean.TRUE.equals(dto.getCorrection());
        String reason = StringUtils.trimToNull(dto.getReason());
        if (beforeMileage != null && dto.getCurrentMileageKm() < beforeMileage && !correction) {
            throw new ServiceException("正常登记的里程不能小于上次记录，请选择纠正里程并填写原因");
        }
        if (correction && reason == null) {
            throw new ServiceException("纠正里程必须填写原因");
        }
        info.setMileageKm(dto.getCurrentMileageKm());
        info.setMileageUpdateTime(LocalDateTime.now());
        info.setMileageSource("admin");
        if (plan.getTargetMileageKm() != null) {
            info.setMaintenanceRemainingKm(plan.getTargetMileageKm() - dto.getCurrentMileageKm());
        }
        if (orderInfoMapper.updateById(info) != 1) {
            throw new ServiceException("车辆里程更新失败，请刷新后重试");
        }
        touchPlan(plan);
        appendEvent(plan, correction ? "mileage_correction" : "mileage_update", null,
            beforeMileage, dto.getCurrentMileageKm(), plan.getTargetMileageKm(), plan.getTargetMileageKm(), reason, "admin");
        enqueueAutomaticIfDue(plan, "后台更新车辆里程");
        return getPlan(planId);
    }

    @Transactional(rollbackFor = Exception.class)
    public CarMaintenancePlanVO updatePlan(Long planId, CarMaintenancePlanUpdateDTO dto) {
        CarMaintenancePlan plan = lockAndCheckVersion(planId, dto.getVersion());
        CarOrderInfo info = requireOrderInfo(plan.getOrderId());
        Integer beforeTarget = plan.getTargetMileageKm();
        String beforeStatus = plan.getPlanStatus();
        if (dto.getTargetMileageKm() != null) {
            plan.setTargetMileageKm(dto.getTargetMileageKm());
            plan.setCustomTargetMileageKm(dto.getTargetMileageKm());
        }
        if (dto.getPlanStatus() != null) {
            plan.setPlanStatus(dto.getPlanStatus());
        }
        if ("active".equals(plan.getPlanStatus()) && plan.getTargetMileageKm() == null) {
            applyRuleSnapshotAndTarget(plan, info);
        }
        plan.setRemark(StringUtils.trimToNull(dto.getReason()));
        plan.setUpdateBy(currentUsername());
        if (planMapper.updateById(plan) != 1) {
            throw new ServiceException("车辆保养计划已被其他人修改，请刷新后重试");
        }
        if (plan.getTargetMileageKm() != null && info.getMileageKm() != null) {
            info.setMaintenanceRemainingKm(plan.getTargetMileageKm() - info.getMileageKm());
            orderInfoMapper.updateById(info);
        }
        appendEvent(plan, Objects.equals(beforeStatus, plan.getPlanStatus()) ? "plan_adjust" : "plan_status", null,
            info.getMileageKm(), info.getMileageKm(), beforeTarget, plan.getTargetMileageKm(), dto.getReason(), "admin");
        enqueueAutomaticIfDue(plan, "后台调整车辆保养计划");
        return getPlan(planId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void sendManualReminder(Long planId, CarMaintenanceManualReminderDTO dto) {
        CarMaintenancePlan plan = planMapper.selectByIdForUpdate(planId);
        if (plan == null) {
            throw new ServiceException("车辆保养计划不存在");
        }
        CarMaintenancePlanEvent existingRequest = eventMapper.selectOne(new LambdaQueryWrapper<CarMaintenancePlanEvent>()
            .eq(CarMaintenancePlanEvent::getRequestId, dto.getRequestId()).last("LIMIT 1"));
        if (existingRequest != null) {
            if (Objects.equals(existingRequest.getPlanId(), planId)) {
                return;
            }
            throw new ServiceException("提醒请求ID已经被其他车辆使用，请重新发起");
        }
        CarMaintenancePlanVO detail = getPlan(planId);
        if (detail.getCurrentMileageKm() == null || detail.getTargetMileageKm() == null) {
            throw new ServiceException("当前里程和目标里程录入完整后才能发送提醒");
        }
        plan.setLastManualReminderTime(LocalDateTime.now());
        touchPlan(plan);
        appendEvent(plan, "manual_reminder", dto.getRequestId(), detail.getCurrentMileageKm(),
            detail.getCurrentMileageKm(), detail.getTargetMileageKm(), detail.getTargetMileageKm(), dto.getReason(), "admin");
        appendNotificationEvent(plan, detail, "manual", "vehicle-maintenance:manual:" + dto.getRequestId());
    }

    /** 用户修改阈值或重新开启提醒后，立即评估其全部有效车辆。 */
    @Transactional(rollbackFor = Exception.class)
    public void evaluateOwnerPlans(Long userId) {
        for (CarMaintenancePlanVO candidate : planMapper.selectAutoReminderCandidates(userId, 100)) {
            CarMaintenancePlan plan = planMapper.selectByIdForUpdate(candidate.getId());
            if (plan != null) {
                enqueueAutomaticIfDue(plan, "车主更新保养提醒设置");
            }
        }
    }

    /** 定时补偿只核对已存里程，不估算车辆行驶数据。 */
    @Transactional(rollbackFor = Exception.class)
    public int reconcileDuePlans(int limit) {
        int affected = 0;
        for (CarMaintenancePlanVO candidate : planMapper.selectAutoReminderCandidates(null, Math.max(1, Math.min(limit, 500)))) {
            CarMaintenancePlan plan = planMapper.selectByIdForUpdate(candidate.getId());
            if (plan != null && enqueueAutomaticIfDue(plan, "定时补偿检查")) {
                affected++;
            }
        }
        return affected;
    }

    public List<AppVehicleMaintenancePlanVO> listOwnerPlans(Long userId) {
        return planMapper.selectOwnerPlans(userId);
    }

    /** 订单完成交付后创建新计划；规则缺失时保留待确认状态，避免猜测厂家口径。 */
    @Transactional(rollbackFor = Exception.class)
    public void ensurePlanForDeliveredOrder(Long orderId) {
        if (orderId == null || planMapper.selectCount(new LambdaQueryWrapper<CarMaintenancePlan>()
            .eq(CarMaintenancePlan::getOrderId, orderId)) > 0) {
            return;
        }
        CarOrder order = orderMapper.selectById(orderId);
        CarOrderInfo info = orderInfoMapper.selectById(orderId);
        if (order == null || order.getDeliveredTime() == null || info == null || info.getVehicleId() == null) {
            return;
        }
        Long userId = order.getCustomerUserId() == null ? order.getUserId() : order.getCustomerUserId();
        if (userId == null) {
            return;
        }
        CarMaintenancePlan plan = new CarMaintenancePlan();
        plan.setOrderId(orderId);
        plan.setVehicleId(info.getVehicleId());
        plan.setUserId(userId);
        plan.setCycleNo(1);
        plan.setPlanStatus("pending_confirmation");
        plan.setVersion(0);
        plan.setCreateBy("system");
        applyRuleSnapshotAndTarget(plan, info);
        if (plan.getTargetMileageKm() != null) {
            plan.setPlanStatus("active");
        }
        try {
            planMapper.insert(plan);
        } catch (DuplicateKeyException exception) {
            // 同一交付事件可能被多个实例并发消费，订单唯一键已经保证只保留一份计划，后到请求按幂等成功处理。
            if (planMapper.selectCount(new LambdaQueryWrapper<CarMaintenancePlan>()
                .eq(CarMaintenancePlan::getOrderId, orderId)) == 0) {
                throw exception;
            }
        }
    }

    /** 售后完工后滚动到下一周期，显式的下次建议里程优先于厂家规则。 */
    @Transactional(rollbackFor = Exception.class)
    public void completeMaintenance(Long orderId, Integer currentMileageKm, Integer nextTargetMileageKm) {
        CarMaintenancePlan existing = planMapper.selectOne(new LambdaQueryWrapper<CarMaintenancePlan>()
            .eq(CarMaintenancePlan::getOrderId, orderId).last("LIMIT 1"));
        if (existing == null) {
            ensurePlanForDeliveredOrder(orderId);
            existing = planMapper.selectOne(new LambdaQueryWrapper<CarMaintenancePlan>()
                .eq(CarMaintenancePlan::getOrderId, orderId).last("LIMIT 1"));
        }
        if (existing == null) {
            return;
        }
        CarMaintenancePlan plan = planMapper.selectByIdForUpdate(existing.getId());
        Integer beforeTarget = plan.getTargetMileageKm();
        plan.setCycleNo((plan.getCycleNo() == null ? 1 : plan.getCycleNo()) + 1);
        plan.setAutoRemindedCycle(null);
        plan.setLastAutoReminderTime(null);
        plan.setCustomTargetMileageKm(nextTargetMileageKm);
        plan.setTargetMileageKm(nextTargetMileageKm);
        if (plan.getTargetMileageKm() == null) {
            // 工单未给出下次建议里程时，从规则快照推到首个严格大于完工里程的目标，避免新周期一创建即超期。
            plan.setTargetMileageKm(calculateNextTarget(plan.getFirstMaintenanceMileageKm(),
                plan.getRegularIntervalKm(), currentMileageKm));
        }
        plan.setPlanStatus(plan.getTargetMileageKm() == null ? "pending_confirmation" : "active");
        plan.setUpdateBy(currentUsername());
        if (planMapper.updateById(plan) != 1) {
            throw new ServiceException("车辆保养计划已被其他人修改，请刷新后重试");
        }
        CarOrderInfo info = requireOrderInfo(orderId);
        info.setMaintenanceRemainingKm(plan.getTargetMileageKm() == null || currentMileageKm == null
            ? null : plan.getTargetMileageKm() - currentMileageKm);
        orderInfoMapper.updateById(info);
        appendEvent(plan, "maintenance_complete", null, currentMileageKm, currentMileageKm,
            beforeTarget, plan.getTargetMileageKm(), "维保完工后滚动下一保养周期", "maintenance");
    }

    /** Outbox 消费阶段按入队快照执行三通道分发。 */
    public void dispatchNotificationFromOutbox(BusinessOutbox event) throws Exception {
        JsonNode payload = objectMapper.readTree(event.getPayloadJson());
        long receiverUserId = payload.path("receiverUserId").asLong(0L);
        String outId = payload.path("outId").asText(null);
        if (receiverUserId <= 0 || outId == null) {
            throw new IllegalArgumentException("车辆保养提醒缺少接收人或业务幂等键");
        }
        Map<String, String> params = new LinkedHashMap<>();
        JsonNode paramsNode = payload.path("templateParams");
        paramsNode.fields().forEachRemaining(entry -> params.put(entry.getKey(), entry.getValue().asText("")));
        DistMessageNotifyDispatchDTO dto = new DistMessageNotifyDispatchDTO();
        dto.setSceneCode(SCENE_CODE);
        dto.setReceiverUserId(receiverUserId);
        dto.setOutId(outId);
        dto.setWechatPage("/pages/owner/reminder-settings");
        dto.setAppPushTemplateParams(params);
        dto.setSmsTemplateParams(params);
        dto.setWechatData(params);
        DistMessageNotifyDispatchVO result = messageNotifyService.dispatchRecipientSceneNotification(dto);
        if (agentNotificationService != null) {
            Map<String, String> agentParams = new LinkedHashMap<>(params);
            agentNotificationService.dispatchForOrderFromOutbox(SCENE_CODE, payload.path("orderId").asLong(0L),
                outId, agentParams, "ORDER");
        }
        boolean smsFailed = Boolean.TRUE.equals(result.getSmsAttempted())
            && !Boolean.TRUE.equals(result.getSmsSuccess());
        boolean wechatFailed = Boolean.TRUE.equals(result.getWechatAttempted())
            && !Boolean.TRUE.equals(result.getWechatSuccess());
        if (smsFailed || wechatFailed) {
            // 未开启、缺少手机号/OpenID、未订阅等情况没有真正调用外部渠道，不应形成无效重试。
            // 只有供应商已经被调用且返回失败时才交给 Outbox 重试；消息服务会跳过此前已成功的渠道。
            throw new ServiceException("车辆保养提醒外部渠道发送失败");
        }
    }

    private boolean enqueueAutomaticIfDue(CarMaintenancePlan plan, String reason) {
        CarMaintenancePlanVO detail = planMapper.selectManageDetail(plan.getId());
        if (detail == null || !"active".equals(detail.getPlanStatus())
            || !Integer.valueOf(1).equals(detail.getMaintenanceEnabled())
            || detail.getCurrentMileageKm() == null || detail.getTargetMileageKm() == null
            || Objects.equals(plan.getAutoRemindedCycle(), plan.getCycleNo())) {
            return false;
        }
        int threshold = detail.getMaintenanceKmBefore() == null || detail.getMaintenanceKmBefore() < 0
            ? DEFAULT_THRESHOLD_KM : detail.getMaintenanceKmBefore();
        if (!isWithinReminderThreshold(detail.getCurrentMileageKm(), detail.getTargetMileageKm(), threshold)) {
            return false;
        }
        plan.setAutoRemindedCycle(plan.getCycleNo());
        plan.setLastAutoReminderTime(LocalDateTime.now());
        touchPlan(plan);
        appendEvent(plan, "auto_reminder", null, detail.getCurrentMileageKm(), detail.getCurrentMileageKm(),
            detail.getTargetMileageKm(), detail.getTargetMileageKm(), reason, "system");
        appendNotificationEvent(plan, detail, "auto",
            "vehicle-maintenance:auto:" + plan.getId() + ":" + plan.getCycleNo());
        return true;
    }

    private void appendNotificationEvent(CarMaintenancePlan plan, CarMaintenancePlanVO detail,
                                         String triggerType, String idempotencyKey) {
        int remaining = detail.getTargetMileageKm() - detail.getCurrentMileageKm();
        String outId = idempotencyKey;
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("vehicleName", vehicleName(detail));
        params.put("currentMileage", detail.getCurrentMileageKm());
        params.put("targetMileage", detail.getTargetMileageKm());
        params.put("remainingMileage", remaining);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("planId", plan.getId());
        payload.put("orderId", plan.getOrderId());
        payload.put("receiverUserId", plan.getUserId());
        payload.put("outId", outId);
        payload.put("triggerType", triggerType);
        payload.put("templateParams", params);
        outboxService.append("car_maintenance_plan", plan.getId(), EVENT_NOTIFICATION, idempotencyKey, payload);
    }

    private void applyRuleSnapshotAndTarget(CarMaintenancePlan plan, CarOrderInfo info) {
        CarMaintenanceRule rule = ruleMapper.selectOne(new LambdaQueryWrapper<CarMaintenanceRule>()
            .eq(CarMaintenanceRule::getVariantId, info.getVariantId())
            .eq(CarMaintenanceRule::getEnabled, true)
            .last("LIMIT 1"));
        if (rule == null) {
            return;
        }
        plan.setRuleId(rule.getId());
        plan.setRuleVersion(rule.getRuleVersion());
        plan.setFirstMaintenanceMileageKm(rule.getFirstMaintenanceMileageKm());
        plan.setRegularIntervalKm(rule.getRegularIntervalKm());
        int current = info.getMileageKm() == null ? -1 : info.getMileageKm();
        int target = calculateNextTarget(rule.getFirstMaintenanceMileageKm(), rule.getRegularIntervalKm(), current);
        long cycle = current < rule.getFirstMaintenanceMileageKm() ? 1L
            : ((long) current - rule.getFirstMaintenanceMileageKm()) / rule.getRegularIntervalKm() + 2L;
        if (cycle > Integer.MAX_VALUE) {
            throw new ServiceException("厂家保养规则计算出的周期号超出系统范围");
        }
        plan.setCycleNo((int) cycle);
        plan.setTargetMileageKm(target);
    }

    /**
     * 根据厂家规则计算首个严格大于当前里程的目标。这里不按周期号直接相乘，因为超期完工可能跨过多个周期，
     * 必须跳过所有已经失效的目标；缺少任一规则值时返回空，由上层将计划置为待确认。
     */
    static Integer calculateNextTarget(Integer firstMileageKm, Integer intervalKm, Integer currentMileageKm) {
        if (firstMileageKm == null || intervalKm == null || firstMileageKm <= 0 || intervalKm <= 0) {
            return null;
        }
        long current = currentMileageKm == null ? -1L : currentMileageKm.longValue();
        long target = firstMileageKm.longValue();
        if (target <= current) {
            long skippedIntervals = (current - target) / intervalKm + 1L;
            target += skippedIntervals * intervalKm;
        }
        if (target > Integer.MAX_VALUE) {
            throw new ServiceException("厂家保养规则计算出的目标里程超出系统范围");
        }
        return (int) target;
    }

    /** 剩余里程等于阈值、等于零或已经超期都属于提醒区间。 */
    static boolean isWithinReminderThreshold(Integer currentMileageKm, Integer targetMileageKm, Integer thresholdKm) {
        return currentMileageKm != null && targetMileageKm != null && thresholdKm != null && thresholdKm >= 0
            && targetMileageKm - currentMileageKm <= thresholdKm;
    }

    private void appendEvent(CarMaintenancePlan plan, String type, String requestId,
                             Integer beforeMileage, Integer afterMileage,
                             Integer beforeTarget, Integer afterTarget,
                             String reason, String operatorType) {
        CarMaintenancePlanEvent event = new CarMaintenancePlanEvent();
        event.setPlanId(plan.getId());
        event.setCycleNo(plan.getCycleNo());
        event.setEventType(type);
        event.setRequestId(requestId);
        event.setBeforeMileageKm(beforeMileage);
        event.setAfterMileageKm(afterMileage);
        event.setBeforeTargetMileageKm(beforeTarget);
        event.setAfterTargetMileageKm(afterTarget);
        event.setReason(StringUtils.abbreviate(StringUtils.trimToNull(reason), 500));
        event.setOperatorType(operatorType);
        event.setOperatorId(currentUserId());
        event.setOperatorName(currentUsername());
        event.setCreateTime(LocalDateTime.now());
        eventMapper.insert(event);
    }

    private CarMaintenancePlan lockAndCheckVersion(Long planId, Integer version) {
        CarMaintenancePlan plan = planMapper.selectByIdForUpdate(planId);
        if (plan == null) {
            throw new ServiceException("车辆保养计划不存在");
        }
        if (!Objects.equals(plan.getVersion(), version)) {
            throw new ServiceException("车辆保养计划已被其他人修改，请刷新后重试");
        }
        return plan;
    }

    private CarMaintenancePlan requirePlan(Long id) {
        CarMaintenancePlan plan = planMapper.selectById(id);
        if (plan == null) {
            throw new ServiceException("车辆保养计划不存在");
        }
        return plan;
    }

    private CarOrderInfo requireOrderInfo(Long orderId) {
        CarOrderInfo info = orderInfoMapper.selectById(orderId);
        if (info == null) {
            throw new ServiceException("购车订单车辆档案不存在");
        }
        return info;
    }

    private void touchPlan(CarMaintenancePlan plan) {
        plan.setUpdateBy(currentUsername());
        if (planMapper.updateById(plan) != 1) {
            throw new ServiceException("车辆保养计划已被其他人修改，请刷新后重试");
        }
    }

    private String vehicleName(CarMaintenancePlanVO detail) {
        String model = StringUtils.defaultIfBlank(detail.getModelName(), "您的车辆");
        return StringUtils.isBlank(detail.getVariantName()) ? model : model + " " + detail.getVariantName();
    }

    private Long currentUserId() {
        try {
            return SecurityUtils.getUserId();
        } catch (Exception ignored) {
            return 0L;
        }
    }

    private String currentUsername() {
        try {
            return SecurityUtils.getUsername();
        } catch (Exception ignored) {
            return "system";
        }
    }
}
