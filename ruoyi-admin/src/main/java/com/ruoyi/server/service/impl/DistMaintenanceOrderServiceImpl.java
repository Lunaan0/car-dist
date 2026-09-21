package com.ruoyi.server.service.impl;

import com.ruoyi.server.support.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.DistMaintenanceOrderItem;
import com.ruoyi.server.entity.domain.DistMaintenanceService;
import com.ruoyi.server.entity.domain.DistMaintenanceOrder;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.dto.MaintenanceOrderDTO;
import com.ruoyi.server.enums.MaintenanceOrderStatus;
import com.ruoyi.server.enums.ServiceTechnicianSkill;
import com.ruoyi.server.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.server.mapper.DistMaintenanceOrderItemMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.service.IBusinessOutboxService;
import com.ruoyi.server.mq.BusinessEventRouting;
import com.ruoyi.server.service.IDistBusinessAttributionSnapshotService;
import com.ruoyi.server.service.OwnerSalesmanAttributionService;
import com.ruoyi.server.service.ServiceOrderNotificationService;
import com.ruoyi.server.service.MaintenanceAppointmentChangeService;
import com.ruoyi.server.support.MaintenanceAppointmentPolicy;

import com.ruoyi.server.service.IDistMaintenanceOrderService;
import com.ruoyi.server.service.IDistMaintenanceService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * <p>
 * 上门维保预约订单 服务实现类
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
@Service
@RequiredArgsConstructor
public class DistMaintenanceOrderServiceImpl extends ServiceImpl<DistMaintenanceOrderMapper, DistMaintenanceOrder> implements IDistMaintenanceOrderService {

    private static final String DEL_FLAG_NORMAL = "0";

    private final IDistMaintenanceService distMaintenanceServiceService;
    private final DistMaintenanceOrderItemMapper distMaintenanceOrderItemMapper;
    private final IDistBusinessAttributionSnapshotService attributionSnapshotService;
    private final IBusinessOutboxService outboxService;
    private final ServiceOrderNotificationService serviceOrderNotificationService;
    private final DistOrderMapper distOrderMapper;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final MaintenanceAppointmentChangeService appointmentChangeService;
    private final MaintenanceAppointmentPolicy appointmentPolicy;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DistMaintenanceOrder createAppOrder(Long distUserId, String contactName, String contactPhone, MaintenanceOrderDTO dto) {
        if (distUserId == null) {
            throw new ServiceException("当前登录状态已失效，请重新登录");
        }
        OwnerSalesmanAttributionService.ResolvedAttribution attribution =
            attributionSnapshotService.requireOwnerSalesmanAttribution(distUserId);
        if (countCompletedUnpaidByUserId(distUserId) > 0) {
            // 服务完成后形成确定应付款，未结清前禁止再次预约，避免同一用户累积欠款。
            throw new ServiceException("存在未支付的维保订单，请先完成支付后再预约");
        }
        if (dto == null || dto.getServiceIds() == null || dto.getServiceIds().isEmpty()) {
            throw new ServiceException("请至少选择一个维保服务项");
        }
        if (dto.getCarOrderId() == null) {
            throw new ServiceException("服务车辆不能为空");
        }
        if (dto.getAppointmentDate() == null) {
            throw new ServiceException("预约日期不能为空");
        }
        if (StringUtils.isBlank(dto.getAppointmentTime())) {
            throw new ServiceException("预约时段不能为空");
        }
        appointmentPolicy.validateInitialBooking(dto.getAppointmentDate(), dto.getAppointmentTime());
        if (StringUtils.isBlank(dto.getFullAddress())) {
            throw new ServiceException("上门地址不能为空");
        }
        if (StringUtils.isBlank(contactName)) {
            throw new ServiceException("联系人姓名不能为空");
        }
        if (StringUtils.isBlank(contactPhone)) {
            throw new ServiceException("联系人手机号不能为空");
        }

        // 服务车辆必须从当前车主的已交付购车订单解析，不能信任 App 直接提供实车 ID。
        // 两个 ID 会冻结在维保工单上，后续售后完工只允许回写这台车，避免多车用户串车更新里程。
        CarOrder carOrder = distOrderMapper.selectById(dto.getCarOrderId());
        if (carOrder == null || carOrder.getDeliveredTime() == null) {
            throw new ServiceException("服务车辆不存在或尚未交付");
        }
        if (!Objects.equals(carOrder.getCustomerUserId(), distUserId)
            && !Objects.equals(carOrder.getUserId(), distUserId)) {
            throw new ServiceException("服务车辆不属于当前用户");
        }
        CarOrderInfo carOrderInfo = carOrderInfoMapper.selectById(carOrder.getId());
        if (carOrderInfo == null || carOrderInfo.getVehicleId() == null) {
            throw new ServiceException("服务车辆尚未绑定实车，请联系售后处理");
        }

        List<Long> distinctServiceIds = new ArrayList<>(new LinkedHashSet<>(dto.getServiceIds()));
        List<DistMaintenanceService> services = distMaintenanceServiceService.list(new LambdaQueryWrapper<DistMaintenanceService>()
            .in(DistMaintenanceService::getId, distinctServiceIds)
            .eq(DistMaintenanceService::getDelFlag, DEL_FLAG_NORMAL)
            .eq(DistMaintenanceService::getStatus, "0"));
        if (services.size() != distinctServiceIds.size()) {
            throw new ServiceException("存在已停用或不存在的维保服务项，请刷新后重试");
        }

        Map<Long, DistMaintenanceService> serviceMap = services.stream()
            .collect(Collectors.toMap(DistMaintenanceService::getId, Function.identity()));

        BigDecimal totalAmount = BigDecimal.ZERO;
        int totalDuration = 0;
        LinkedHashSet<String> requiredSkillCodes = new LinkedHashSet<>();
        List<DistMaintenanceOrderItem> items = new ArrayList<>();
        for (Long serviceId : distinctServiceIds) {
            DistMaintenanceService service = serviceMap.get(serviceId);
            BigDecimal price = service.getPrice() == null ? BigDecimal.ZERO : service.getPrice();
            int duration = service.getEstimatedDuration() == null ? 0 : service.getEstimatedDuration();
            totalAmount = totalAmount.add(price);
            totalDuration += duration;
            requiredSkillCodes.addAll(normalizeRequiredSkills(service.getRequiredSkillCodes()));
            items.add(new DistMaintenanceOrderItem()
                .setServiceId(service.getId())
                .setServiceName(service.getServiceName())
                .setServiceDesc(service.getServiceDesc())
                .setPrice(price)
                .setCost(service.getCost())
                .setQuantity(1)
                .setEstimatedDuration(duration)
                .setSubtotal(price));
        }

        DistMaintenanceOrder order = new DistMaintenanceOrder()
            .setOrderNo(generateOrderNo())
            .setUserId(distUserId)
            .setCarOrderId(carOrder.getId())
            .setVehicleId(carOrderInfo.getVehicleId())
            // 门店收益、门店订单中心和后续支付快照都依赖该字段；必须在下单时按车主业务员归属冻结，
            // 不能等技师派单后再推导，否则已支付订单会因为门店为空而遗漏门店实收。
            .setStoreId(attribution.storeId())
            .setContactName(contactName)
            .setContactPhone(contactPhone)
            .setFullAddress(dto.getFullAddress())
            .setAppointmentDate(dto.getAppointmentDate())
            .setAppointmentTime(dto.getAppointmentTime())
            .setRequiredSkillCodes(String.join(",", requiredSkillCodes))
            .setEstimatedDuration(totalDuration)
            .setServiceFee(totalAmount)
            .setTotalAmount(totalAmount)
            .setOrderStatus(MaintenanceOrderStatus.WAITING.getCode())
            .setPayStatus("0")
            // 评价更新使用 reviewed=0 作为并发条件；显式赋值避免依赖不同环境的数据库默认值。
            .setReviewed("0")
            .setReviewDeleted("0")
            .setAdminReviewDeleted("0")
            .setDelFlag(DEL_FLAG_NORMAL);
        if (!save(order)) {
            throw new ServiceException("提交上门维保预约失败");
        }

        items.forEach(item -> item.setOrderId(order.getId()));
        if (!items.isEmpty() && !items.stream().allMatch(item -> distMaintenanceOrderItemMapper.insert(item) == 1)) {
            throw new ServiceException("保存维保服务项明细失败");
        }
        attributionSnapshotService.captureOwnerAttribution(
            "after_sale", "maintenance_order_commission", order.getId(), order.getOrderNo(),
            distUserId, attribution
        );
        serviceOrderNotificationService.appendMaintenanceEvent(
            order, "created", MaintenanceOrderStatus.WAITING.getText(), false);
        return order;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<DistMaintenanceOrder> listAppOrders(Long distUserId) {
        if (distUserId == null) {
            throw new ServiceException("当前登录状态已失效，请重新登录");
        }
        return list(new LambdaQueryWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getUserId, distUserId)
            .eq(DistMaintenanceOrder::getDelFlag, DEL_FLAG_NORMAL)
            .orderByDesc(DistMaintenanceOrder::getId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DistMaintenanceOrder getAppOrderDetail(Long distUserId, Long orderId) {
        if (distUserId == null) {
            throw new ServiceException("当前登录状态已失效，请重新登录");
        }
        DistMaintenanceOrder order = getOne(new LambdaQueryWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getId, orderId)
            .eq(DistMaintenanceOrder::getUserId, distUserId)
            .eq(DistMaintenanceOrder::getDelFlag, DEL_FLAG_NORMAL)
            .last("limit 1"));
        if (order == null) {
            throw new ServiceException("维保订单不存在");
        }
        return order;
    }

    @Override
    public List<DistMaintenanceOrderItem> listOrderItems(Long orderId) {
        return distMaintenanceOrderItemMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrderItem>()
            .eq(DistMaintenanceOrderItem::getOrderId, orderId)
            .orderByAsc(DistMaintenanceOrderItem::getId));
    }

    @Override
    public Map<Long, List<DistMaintenanceOrderItem>> listOrderItems(Collection<Long> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<DistMaintenanceOrderItem>> result = new LinkedHashMap<>();
        distMaintenanceOrderItemMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrderItem>()
                .in(DistMaintenanceOrderItem::getOrderId, new LinkedHashSet<>(orderIds))
                .orderByAsc(DistMaintenanceOrderItem::getOrderId)
                .orderByAsc(DistMaintenanceOrderItem::getId))
            .forEach(item -> result.computeIfAbsent(item.getOrderId(), key -> new ArrayList<>()).add(item));
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignTechnician(Long orderId, Long technicianId) {
        if (!update(new LambdaUpdateWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getId, orderId)
            .eq(DistMaintenanceOrder::getDelFlag, DEL_FLAG_NORMAL)
            .eq(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.WAITING.getCode())
            .isNull(DistMaintenanceOrder::getTechnicianId)
            // 门店归属由订单来源预先固化；派单只变更承接人，避免技师转店或独立接单改变门店业绩。
            .set(DistMaintenanceOrder::getTechnicianId, technicianId))) {
            throw new ServiceException("订单已派给技师或状态已变化，请刷新后查看");
        }
        serviceOrderNotificationService.appendMaintenanceEvent(
            requireOrder(orderId), "assigned", "已派工", false, "created");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void acceptByTechnician(Long orderId, Long technicianId) {
        transitionForTechnician(orderId, technicianId, MaintenanceOrderStatus.WAITING,
            MaintenanceOrderStatus.ACCEPTED, "维保订单已被改派或状态已变化，请刷新后重试");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void startByTechnician(Long orderId, Long technicianId) {
        DistMaintenanceOrder order = appointmentChangeService.lockOrderForChangeCoordination(orderId);
        appointmentChangeService.assertNoPending(orderId);
        LocalDateTime appointmentStart = parseAppointmentStart(order);
        if (appointmentStart != null && appointmentStart.isAfter(LocalDateTime.now())) {
            // “服务中”以预约开始时间为下限，避免技师接单后提前把尚未到时的预约推进。
            throw new ServiceException("未到预约服务时间，暂不能开始服务");
        }
        transitionForTechnician(orderId, technicianId, MaintenanceOrderStatus.ACCEPTED,
            MaintenanceOrderStatus.SERVICING, "当前维保订单无法开始服务");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completeByTechnician(Long orderId, Long technicianId, String completionImages, String completionRemark) {
        // 维保必须依次完成确认接单和开始服务，只有状态 2 才能提交完工资料。
        // technicianId 与状态条件同时保留，防止未确认、未开工或其他技师越权完工。
        if (!update(new LambdaUpdateWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getId, orderId)
            .eq(DistMaintenanceOrder::getDelFlag, DEL_FLAG_NORMAL)
            .eq(DistMaintenanceOrder::getTechnicianId, technicianId)
            .eq(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.SERVICING.getCode())
            .set(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.COMPLETED.getCode())
            .set(DistMaintenanceOrder::getFinishTime, LocalDateTime.now())
            .set(DistMaintenanceOrder::getCompletionImages, completionImages)
            .set(DistMaintenanceOrder::getCompletionRemark, completionRemark))) {
            throw new ServiceException("当前维保订单无法确认完成");
        }
        appendCompletionIncomeEvent(orderId);
        serviceOrderNotificationService.appendMaintenanceEvent(
            requireOrder(orderId), "completed", MaintenanceOrderStatus.COMPLETED.getText(), true,
            "created", "assigned", "accepted", "servicing");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completeFromAfterSale(Long orderId) {
        DistMaintenanceOrder order = requireOrder(orderId);
        MaintenanceOrderStatus current = MaintenanceOrderStatus.fromCode(order.getOrderStatus());
        if (current != MaintenanceOrderStatus.SERVICING) {
            throw new ServiceException("仅服务中的维保工单可以完工");
        }
        if (!update(new LambdaUpdateWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getId, orderId)
            .eq(DistMaintenanceOrder::getOrderStatus, current.getCode())
            .set(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.COMPLETED.getCode())
            .set(DistMaintenanceOrder::getFinishTime, java.time.LocalDateTime.now()))) {
            throw new ServiceException("维保工单状态已变化，请刷新后重试");
        }
        appendCompletionIncomeEvent(orderId);
        serviceOrderNotificationService.appendMaintenanceEvent(
            requireOrder(orderId), "completed", MaintenanceOrderStatus.COMPLETED.getText(), true,
            "created", "assigned", "accepted", "servicing");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DistMaintenanceOrder advanceFromAdmin(Long orderId) {
        DistMaintenanceOrder order = appointmentChangeService.lockOrderForChangeCoordination(orderId);
        if (order.getTechnicianId() == null) {
            throw new ServiceException("请先为维保订单指派接单技师");
        }
        MaintenanceOrderStatus current = MaintenanceOrderStatus.fromCode(order.getOrderStatus());
        if (current == null) {
            throw new ServiceException("维保订单状态无效，无法推进");
        }
        if (current == MaintenanceOrderStatus.ACCEPTED) {
            appointmentChangeService.assertNoPending(orderId);
        }
        switch (current) {
            case WAITING -> transitionForTechnician(orderId, order.getTechnicianId(),
                MaintenanceOrderStatus.WAITING, MaintenanceOrderStatus.ACCEPTED,
                "维保订单状态已变化，请刷新后重试");
            case ACCEPTED -> transitionForTechnician(orderId, order.getTechnicianId(),
                MaintenanceOrderStatus.ACCEPTED, MaintenanceOrderStatus.SERVICING,
                "维保订单状态已变化，请刷新后重试");
            case SERVICING -> completeByTechnician(orderId, order.getTechnicianId(), null, null);
            case COMPLETED, CANCELLED -> throw new ServiceException("当前维保订单已处于终态，无法继续推进");
        }
        return requireOrder(orderId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DistMaintenanceOrder advanceFromStore(Long orderId, String expectedStatus) {
        if (StringUtils.isBlank(expectedStatus)) {
            throw new ServiceException("订单状态不能为空，请刷新后重试");
        }
        DistMaintenanceOrder snapshot = requireOrder(orderId);
        if (!expectedStatus.equals(snapshot.getOrderStatus())) {
            throw new ServiceException("维保订单状态已变化，请刷新后重试");
        }
        MaintenanceOrderStatus current = MaintenanceOrderStatus.fromCode(expectedStatus);
        if (current == null || current == MaintenanceOrderStatus.WAITING) {
            throw new ServiceException(current == MaintenanceOrderStatus.WAITING
                ? "请等待技师确认接单" : "维保订单状态无效，无法推进");
        }
        if (snapshot.getTechnicianId() == null) {
            throw new ServiceException("维保订单缺少接单技师，无法推进");
        }
        if (current == MaintenanceOrderStatus.ACCEPTED) {
            appointmentChangeService.assertNoPending(orderId);
            transitionForTechnician(orderId, snapshot.getTechnicianId(), current,
                MaintenanceOrderStatus.SERVICING, "维保订单状态已变化，请刷新后重试");
        } else if (current == MaintenanceOrderStatus.SERVICING) {
            completeByTechnician(orderId, snapshot.getTechnicianId(), null, null);
        } else {
            throw new ServiceException("当前维保订单已处于终态，无法继续推进");
        }
        return requireOrder(orderId);
    }

    /**
     * 维修订单可能在完工前已支付。支付时因未满足“已完成”条件不会生成佣金台账，
     * 因此完工后必须补发事件，触发针对该订单的即时核算；幂等键保证重复完工请求不重复入账。
     */
    private void appendCompletionIncomeEvent(Long orderId) {
        DistMaintenanceOrder completed = getById(orderId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("orderId", orderId);
        if (completed != null) {
            if (completed.getTechnicianId() != null) {
                payload.put("technicianId", completed.getTechnicianId());
            }
            if (completed.getFinishTime() != null) {
                payload.put("completedAt", completed.getFinishTime());
            }
        }
        outboxService.append(
            "maintenance_order",
            orderId,
            BusinessEventRouting.MAINTENANCE_ORDER_COMPLETED,
            BusinessEventRouting.MAINTENANCE_ORDER_COMPLETED + ":" + orderId,
            payload
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelAppOrder(Long distUserId, Long orderId, String reason) {
        // Controller 的 DTO 校验只能覆盖 HTTP 入口；服务层仍需兜底，避免内部调用绕过校验后写入无效取消原因。
        if (StringUtils.isBlank(reason)) {
            throw new ServiceException("取消原因不能为空");
        }
        DistMaintenanceOrder order = getAppOrderDetail(distUserId, orderId);
        cancelOrder(order, reason.trim(), false, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refreshDueOrderStatuses() {
        // 预约时间不能代替技师“开始服务”或门店明确跟进，避免读取/定时任务隐式改变履约状态。
        appointmentChangeService.expireDueChanges();
    }

    @Override
    public long countCompletedUnpaidByUserId(Long userId) {
        if (userId == null) {
            return 0;
        }
        return count(new LambdaQueryWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getUserId, userId)
            .eq(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.COMPLETED.getCode())
            .eq(DistMaintenanceOrder::getPayStatus, "0")
            .eq(DistMaintenanceOrder::getDelFlag, DEL_FLAG_NORMAL));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelFromAfterSale(Long orderId, String reason) {
        cancelOrder(requireOrder(orderId), reason, true, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelFromStore(Long orderId, String reason) {
        if (StringUtils.isBlank(reason)) {
            throw new ServiceException("取消原因不能为空");
        }
        cancelOrder(requireOrder(orderId), reason.trim(), false, true);
    }

    @Override
    public boolean isCompletedStatus(String status) {
        return MaintenanceOrderStatus.COMPLETED.getCode().equals(status);
    }

    @Override
    public boolean isCancelledStatus(String status) {
        return MaintenanceOrderStatus.CANCELLED.getCode().equals(status);
    }

    private void transitionForTechnician(Long orderId, Long technicianId, MaintenanceOrderStatus expected,
                                         MaintenanceOrderStatus target, String errorMessage) {
        if (!update(new LambdaUpdateWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getId, orderId)
            .eq(DistMaintenanceOrder::getTechnicianId, technicianId)
            .eq(DistMaintenanceOrder::getOrderStatus, expected.getCode())
            .set(DistMaintenanceOrder::getOrderStatus, target.getCode()))) {
            throw new ServiceException(errorMessage);
        }
        DistMaintenanceOrder order = requireOrder(orderId);
        if (target == MaintenanceOrderStatus.ACCEPTED) {
            serviceOrderNotificationService.appendMaintenanceEvent(
                order, "accepted", target.getText(), false, "created", "assigned");
        } else if (target == MaintenanceOrderStatus.SERVICING) {
            serviceOrderNotificationService.appendMaintenanceEvent(
                order, "servicing", target.getText(), false, "created", "assigned", "accepted");
        }
    }

    private void cancelOrder(DistMaintenanceOrder order, String reason, boolean allowServicing,
                             boolean requireUnassigned) {
        MaintenanceOrderStatus current = MaintenanceOrderStatus.fromCode(order.getOrderStatus());
        boolean cancellable = allowServicing
            ? current == MaintenanceOrderStatus.WAITING || current == MaintenanceOrderStatus.ACCEPTED
                || current == MaintenanceOrderStatus.SERVICING
            : current == MaintenanceOrderStatus.WAITING;
        if (!cancellable) {
            throw new ServiceException("当前维保订单无法取消");
        }
        if (!update(new LambdaUpdateWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getId, order.getId())
            .eq(DistMaintenanceOrder::getOrderStatus, current.getCode())
            .isNull(requireUnassigned, DistMaintenanceOrder::getTechnicianId)
            .set(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.CANCELLED.getCode())
            .set(DistMaintenanceOrder::getRemark, reason == null ? null : reason.trim()))) {
            throw new ServiceException("维保订单状态已变化，请刷新后重试");
        }
        serviceOrderNotificationService.appendMaintenanceEvent(
            requireOrder(order.getId()), "cancelled", MaintenanceOrderStatus.CANCELLED.getText(), true,
            "created", "assigned", "accepted", "servicing");
        appointmentChangeService.expireForCancelledOrder(order.getId());
    }

    private DistMaintenanceOrder requireOrder(Long orderId) {
        DistMaintenanceOrder order = getById(orderId);
        if (order == null || !DEL_FLAG_NORMAL.equals(order.getDelFlag())) {
            throw new ServiceException("维保订单不存在");
        }
        return order;
    }

    /**
     * 历史预约时段可兼容“09:00-11:00”，状态机只使用首个时间作为开始边界。
     */
    private LocalDateTime parseAppointmentStart(DistMaintenanceOrder order) {
        if (order.getAppointmentDate() == null || StringUtils.isBlank(order.getAppointmentTime())) {
            return null;
        }
        String timeText = order.getAppointmentTime().trim();
        int separator = timeText.indexOf('-');
        if (separator > 0) {
            timeText = timeText.substring(0, separator).trim();
        }
        try {
            return LocalDateTime.of(order.getAppointmentDate(),
                LocalTime.parse(timeText, DateTimeFormatter.ofPattern("HH:mm")));
        } catch (DateTimeParseException exception) {
            // 异常历史时段不得被自动误推进，仍由技师手动开始服务。
            return null;
        }
    }

    /** 使用全局唯一的 Snowflake ID，避免“查询最大序号再加一”的并发碰撞。 */
    private String generateOrderNo() {
        return "MB" + IdWorker.getIdStr();
    }

    /** Rejects incomplete catalog configuration before an order can be created. */
    private java.util.Set<String> normalizeRequiredSkills(String configuredCodes) {
        if (StringUtils.isBlank(configuredCodes)) {
            throw new ServiceException("维保服务未配置必需技能，暂不能创建预约订单");
        }
        LinkedHashSet<String> codes = new LinkedHashSet<>();
        for (String rawCode : configuredCodes.split(",")) {
            ServiceTechnicianSkill skill = ServiceTechnicianSkill.fromCode(rawCode);
            if (skill == null) {
                throw new ServiceException("维保服务配置了无效的必需技能");
            }
            codes.add(skill.name());
        }
        if (codes.isEmpty()) {
            throw new ServiceException("维保服务未配置必需技能，暂不能创建预约订单");
        }
        return codes;
    }
}
