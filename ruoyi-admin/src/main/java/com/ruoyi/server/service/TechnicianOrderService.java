package com.ruoyi.server.service;

import com.ruoyi.server.support.*;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.DistAccessoryOrder;
import com.ruoyi.server.entity.domain.DistAccessoryOrderItem;
import com.ruoyi.server.entity.domain.DistMaintenanceOrder;
import com.ruoyi.server.entity.domain.DistRescueOrder;
import com.ruoyi.server.entity.domain.DistServiceTechnician;
import com.ruoyi.server.entity.dto.TechnicianOrderCompleteDTO;
import com.ruoyi.server.entity.dto.TechnicianOrderQueryDTO;
import com.ruoyi.server.entity.vo.ServiceTechnicianCandidateVO;
import com.ruoyi.server.entity.vo.TechnicianOrderDetailVO;
import com.ruoyi.server.entity.vo.TechnicianOrderVO;
import com.ruoyi.server.entity.vo.AppMaintenanceVO;
import com.ruoyi.server.enums.AccessoryOrderStatus;
import com.ruoyi.server.enums.MaintenanceOrderStatus;
import com.ruoyi.server.enums.RescueOrderStatus;
import com.ruoyi.server.mapper.DistAccessoryOrderMapper;
import com.ruoyi.server.mapper.DistAccessoryOrderItemMapper;
import com.ruoyi.server.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.server.mapper.DistRescueOrderMapper;
import com.ruoyi.server.mq.BusinessEventRouting;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 技师订单统一应用服务。
 *
 * <p>后台派单与技师端自主接单最终操作的是同一组维保、救援和配件订单，因此统一放在该服务中维护。
 * Controller 仍按管理端、技师端分别保留，避免改变接口地址和端侧权限边界。</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TechnicianOrderService {
    private static final int MAX_COMPLETION_IMAGES = 3;
    private static final String COMPLETION_IMAGE_FOLDER = "technician-service-completion";
    private static final String ASSIGNMENT_NOTIFICATION_SCENE = "technician_order_assignment";
    private static final String DETAIL_UNAVAILABLE_MESSAGE = "订单不可查看或状态已变化，请刷新列表";
    private static final String ACCESS_STAGE_AVAILABLE_PREVIEW = "AVAILABLE_PREVIEW";
    private static final String ACCESS_STAGE_ASSIGNED_ACTIVE = "ASSIGNED_ACTIVE";
    private static final String ACCESS_STAGE_OWNED_HISTORY = "OWNED_HISTORY";

    private final IDistServiceTechnicianService technicianService;
    private final TechnicianOrderEligibilityService eligibilityService;
    private final IDistMaintenanceOrderService maintenanceOrderService;
    private final IDistRescueOrderService rescueOrderService;
    private final DistRescueOrderMapper rescueOrderMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistAccessoryOrderMapper accessoryOrderMapper;
    private final DistAccessoryOrderItemMapper accessoryOrderItemMapper;
    private final ObjectMapper objectMapper;
    private final TechnicianOrderPriorityPolicy priorityPolicy;
    private final MaintenanceAppointmentChangeService appointmentChangeService;
    /** 保留构造器兼容；通知发送已迁移到 Outbox，生产代码不直接调用该服务。 */
    private final DistMessageNotifyService messageNotifyService;
    /** 旧版单测和无 Outbox 的离线工具可不提供该旁路依赖；正式应用由 Spring 注入。 */
    @Autowired(required = false)
    private IBusinessOutboxService outboxService;

    /** 查询可承接指定订单类型的技师，供管理端新建派单时使用。 */
    public List<ServiceTechnicianCandidateVO> listCandidates(String orderType) {
        return toCandidateVOs(technicianService.listAssignable(normalizeDispatchType(orderType)));
    }

    /** 候选列表和最终派单使用相同的订单技能快照与技师审核口径。 */
    public List<ServiceTechnicianCandidateVO> listCandidates(String orderType, Long orderId) {
        String type = normalizeDispatchType(orderType);
        assertDispatchable(type, orderId);
        Set<String> requiredSkills = eligibilityService.resolveRequiredSkills(type, orderId);
        return toCandidateVOs(technicianService.listAssignable(type).stream()
            .filter(technician -> technicianService.hasApprovedSkills(technician.getId(), requiredSkills))
            .toList());
    }

    /**
     * 返回按实时评分排序且满足订单技能要求的技师实体，供自动派单编排使用。
     * excludedUserId 用于阻止技师把自己创建的服务订单自动派回自己。
     */
    public List<DistServiceTechnician> listAssignableTechnicians(String orderType, Long orderId, Long excludedUserId) {
        String type = normalizeDispatchType(orderType);
        assertDispatchable(type, orderId);
        Set<String> requiredSkills = eligibilityService.resolveRequiredSkills(type, orderId);
        return technicianService.listAssignable(type).stream()
            .filter(technician -> excludedUserId == null || !excludedUserId.equals(technician.getUserId()))
            .filter(technician -> technicianService.hasApprovedSkills(technician.getId(), requiredSkills))
            .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void assign(String orderType, Long orderId, Long technicianId) {
        String type = normalizeDispatchType(orderType);
        // 候选弹窗打开后，自动派单或其他管理员可能已经抢先处理订单。先校验当前快照可提供
        // 清晰的业务提示，底层 assignTechnician 仍保留带状态和 technician_id 的条件更新处理并发窗口。
        String orderNo = assertDispatchable(type, orderId);
        DistServiceTechnician technician = technicianService.requireAssignableForUpdate(technicianId, type,
            eligibilityService.resolveRequiredSkills(type, orderId));
        if (TechnicianOrderEligibilityService.ORDER_MAINTENANCE.equals(type)) {
            maintenanceOrderService.assignTechnician(orderId, technicianId);
        } else if (TechnicianOrderEligibilityService.ORDER_RESCUE.equals(type)) {
            rescueOrderService.assignTechnician(orderId, technicianId);
        } else {
            int rows = accessoryOrderMapper.update(null, new LambdaUpdateWrapper<DistAccessoryOrder>()
                .eq(DistAccessoryOrder::getId, orderId)
                .eq(DistAccessoryOrder::getDelFlag, "0")
                .eq(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.PAID.getCode())
                .isNull(DistAccessoryOrder::getTechnicianId)
                .set(DistAccessoryOrder::getTechnicianId, technicianId));
            if (rows != 1) {
                throw new ServiceException("配件订单已被其他技师承接或状态已变化，请刷新后重试");
            }
        }
        publishAssignmentNotification(type, orderId, orderNo, technician);
    }

    /**
     * 人工派单与自动派单都经过 assign；自主抢单不经过这里，因此不会重复生成“收到派单”消息。
     * 个人通知服务在当前事务提交后落库，派单回滚时不会留下误导技师的未读通知。
     */
    private void publishAssignmentNotification(String orderType, Long orderId, String orderNo,
                                               DistServiceTechnician technician) {
        if (technician.getUserId() == null) {
            throw new ServiceException("该技师未绑定 App 账号，不能发送派单通知");
        }
        if (outboxService == null) {
            // 指派与通知必须在同一事务内完成；通知基础设施不可用时回滚订单归属，避免门店看到假成功。
            throw new ServiceException("派单通知服务暂不可用，请稍后重试");
        }
        String orderName;
        if (TechnicianOrderEligibilityService.ORDER_MAINTENANCE.equals(orderType)) {
            orderName = "上门维保";
        } else if (TechnicianOrderEligibilityService.ORDER_RESCUE.equals(orderType)) {
            orderName = "道路救援";
        } else {
            orderName = "配件配送";
        }
        String displayOrderNo = orderNo == null ? String.valueOf(orderId) : orderNo;
        String outId = "technician-order-assignment:" + orderType + ":" + orderId + ":" + technician.getUserId();
        outboxService.appendPersonalSceneTemplatePublish("service_order", orderId, ASSIGNMENT_NOTIFICATION_SCENE,
            technician.getUserId(), outId, Map.of("orderType", orderName, "orderNo", displayOrderNo),
            "service_order", orderId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void accept(Long userId, String orderType, Long orderId) {
        String type = normalizeDispatchType(orderType);
        DistServiceTechnician technician = technicianService.requireApprovedByUserId(userId);
        if (TechnicianOrderEligibilityService.ORDER_MAINTENANCE.equals(type)) {
            maintenanceOrderService.acceptByTechnician(orderId, technician.getId());
        } else if (TechnicianOrderEligibilityService.ORDER_RESCUE.equals(type)) {
            rescueOrderService.acceptByTechnician(orderId, technician.getId(), userId, technician.getName());
        } else {
            int rows = accessoryOrderMapper.update(null, new LambdaUpdateWrapper<DistAccessoryOrder>()
                .eq(DistAccessoryOrder::getId, orderId)
                .eq(DistAccessoryOrder::getDelFlag, "0")
                .eq(DistAccessoryOrder::getTechnicianId, technician.getId())
                .eq(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.PAID.getCode())
                .isNull(DistAccessoryOrder::getShippedAt)
                .set(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.SHIPPED.getCode())
                .set(DistAccessoryOrder::getShippedAt, LocalDateTime.now()));
            if (rows != 1) {
                throw new ServiceException("配件订单不可确认接单或状态已变化，请刷新后重试");
            }
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void start(Long userId, String orderType, Long orderId) {
        String type = normalizeDispatchType(orderType);
        DistServiceTechnician technician = technicianService.requireApprovedByUserId(userId);
        if (TechnicianOrderEligibilityService.ORDER_MAINTENANCE.equals(type)) {
            maintenanceOrderService.startByTechnician(orderId, technician.getId());
        } else {
            rescueOrderService.startByTechnician(orderId, technician.getId(), userId, technician.getName());
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void complete(Long userId, String orderType, Long orderId) {
        complete(userId, orderType, orderId, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public void complete(Long userId, String orderType, Long orderId, TechnicianOrderCompleteDTO completion) {
        String type = normalizeCompletionType(orderType);
        DistServiceTechnician technician = technicianService.requireApprovedByUserId(userId);
        CompletionEvidence evidence = normalizeCompletionEvidence(userId, completion);
        if (TechnicianOrderEligibilityService.ORDER_MAINTENANCE.equals(type)) {
            maintenanceOrderService.completeByTechnician(orderId, technician.getId(),
                evidence.images(), evidence.remark());
            return;
        }
        if (TechnicianOrderEligibilityService.ORDER_ACCESSORY.equals(type)) {
            // 归属、当前状态与完工写入放在同一条条件更新中，防止重复提交或其他技师越权完工。
            LocalDateTime completedAt = LocalDateTime.now();
            if (accessoryOrderMapper.update(null, new LambdaUpdateWrapper<DistAccessoryOrder>()
                .eq(DistAccessoryOrder::getId, orderId)
                .eq(DistAccessoryOrder::getDelFlag, "0")
                .eq(DistAccessoryOrder::getTechnicianId, technician.getId())
                .eq(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.SHIPPED.getCode())
                .set(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.COMPLETED.getCode())
                .set(DistAccessoryOrder::getCompletedAt, completedAt)
                .set(DistAccessoryOrder::getCompletionImages, evidence.images())
                .set(DistAccessoryOrder::getCompletionRemark, evidence.remark())) != 1) {
                throw new ServiceException("配件订单不可完成、已被处理或不属于当前技师，请刷新后重试");
            }
            if (outboxService != null) {
                outboxService.append(
                    "accessory_order",
                    orderId,
                    BusinessEventRouting.ACCESSORY_ORDER_COMPLETED,
                    BusinessEventRouting.ACCESSORY_ORDER_COMPLETED + ":" + orderId,
                    Map.of("orderId", orderId, "technicianId", technician.getId(), "completedAt", completedAt)
                );
            }
            return;
        }
        rescueOrderService.completeByTechnician(orderId, technician.getId(), userId, technician.getName(),
            evidence.images(), evidence.remark());
    }

    public IPage<TechnicianOrderVO> listAvailable(Long userId, TechnicianOrderQueryDTO query) {
        DistServiceTechnician technician = technicianService.requireApprovedByUserId(userId);
        // 暂停接单只限制新的抢单操作，不影响已认证技师进入工作台或查看自己的历史、处理中订单。
        // 待接列表在暂停期间返回空分页，避免管理端正常暂停操作被 App 误呈现为接口异常。
        if (!"AVAILABLE".equals(technician.getServiceStatus())) {
            return page(List.of(), query);
        }
        BigDecimal liveRating = liveRating(technician.getId());
        List<TechnicianOrderVO> records = new ArrayList<>();
        rescueOrderMapper.selectList(new LambdaQueryWrapper<DistRescueOrder>()
                .eq(DistRescueOrder::getDelFlag, "0").eq(DistRescueOrder::getOrderStatus, RescueOrderStatus.PENDING.getCode())
                .isNull(DistRescueOrder::getTechnicianId)
                // 自主接单仅面向其他用户的服务需求。下单账号缺失的历史脏数据也不开放，
                // 以免技师通过待接列表承接本人或归属不明确的订单。
                .isNotNull(DistRescueOrder::getUserId).ne(DistRescueOrder::getUserId, userId)
                .orderByAsc(DistRescueOrder::getCreateTime))
            .forEach(order -> appendIfQualified(records, technician, liveRating,
                TechnicianOrderEligibilityService.ORDER_RESCUE, order.getId(), order.getCreateTime(), () -> rescuePreviewVo(order)));
        maintenanceOrderMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrder>()
                .eq(DistMaintenanceOrder::getDelFlag, "0").eq(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.WAITING.getCode())
                .isNull(DistMaintenanceOrder::getTechnicianId)
                .isNotNull(DistMaintenanceOrder::getUserId).ne(DistMaintenanceOrder::getUserId, userId)
                .orderByAsc(DistMaintenanceOrder::getAppointmentDate).orderByAsc(DistMaintenanceOrder::getAppointmentTime))
            .forEach(order -> appendIfQualified(records, technician, liveRating,
                TechnicianOrderEligibilityService.ORDER_MAINTENANCE, order.getId(), order.getCreateTime(), () -> maintenancePreviewVo(order)));
        // 配件配送和到店安装没有指定技能门槛；已审核且空闲的技师均可承接。
        accessoryOrderMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrder>()
                .eq(DistAccessoryOrder::getDelFlag, "0").eq(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.PAID.getCode())
                .isNull(DistAccessoryOrder::getTechnicianId)
                .isNotNull(DistAccessoryOrder::getUserId).ne(DistAccessoryOrder::getUserId, userId)
                .orderByAsc(DistAccessoryOrder::getPaidAt))
            .forEach(order -> records.add(accessoryPreviewVo(order)));
        decorateMaintenanceRecords(records);
        sanitizeMaintenanceServiceDescriptions(records);
        sanitizeAvailablePreviewText(records);
        records.sort(Comparator.comparing(TechnicianOrderVO::getCreateTime, Comparator.nullsLast(Comparator.naturalOrder())));
        return page(records, query);
    }

    /**
     * 按订单当前归属和履约阶段返回最小化详情。
     * 待接订单沿用列表与 claim 的技能、评分和状态校验，并显示履约地址但不返回电话；
     * 只有当前承接技师可在履约阶段读取拨号所需的原始电话。
     */
    public TechnicianOrderDetailVO getDetail(Long userId, String orderType, Long orderId) {
        DistServiceTechnician technician = technicianService.requireApprovedByUserId(userId);
        if (orderId == null || orderId <= 0) {
            throw detailUnavailable();
        }

        final String type;
        try {
            // 与 claim 使用同一订单类型规范化入口，类型无效时也不暴露订单是否存在。
            type = eligibilityService.normalizeOrderType(orderType);
        } catch (ServiceException exception) {
            throw detailUnavailable();
        }

        TechnicianOrderVO summary;
        String accessStage;
        String fulfilmentPhone = null;
        String serviceAddress = null;
        Set<String> previewSkills = null;
        LocalDateTime paidAt = null;
        List<DistAccessoryOrderItem> accessoryItems = null;

        if (TechnicianOrderEligibilityService.ORDER_RESCUE.equals(type)) {
            DistRescueOrder order = rescueOrderMapper.selectById(orderId);
            if (order == null || !"0".equals(order.getDelFlag())) {
                throw detailUnavailable();
            }
            accessStage = resolveDetailAccessStage(technician, userId, order.getTechnicianId(),
                order.getOrderStatus(), RescueOrderStatus.PENDING.getCode(),
                RescueOrderStatus.ON_THE_WAY.getCode(), RescueOrderStatus.RESCUING.getCode(),
                RescueOrderStatus.COMPLETED.getCode(), order.getUserId());
            summary = rescueVo(order);
            if (ACCESS_STAGE_ASSIGNED_ACTIVE.equals(accessStage)) {
                fulfilmentPhone = order.getContactPhone();
                serviceAddress = order.getFullAddress();
            } else if (ACCESS_STAGE_AVAILABLE_PREVIEW.equals(accessStage)) {
                serviceAddress = order.getFullAddress();
                previewSkills = resolvePreviewSkills(technician, type, orderId, order.getCreateTime());
            }
        } else if (TechnicianOrderEligibilityService.ORDER_MAINTENANCE.equals(type)) {
            DistMaintenanceOrder order = maintenanceOrderMapper.selectById(orderId);
            if (order == null || !"0".equals(order.getDelFlag())) {
                throw detailUnavailable();
            }
            accessStage = resolveDetailAccessStage(technician, userId, order.getTechnicianId(),
                order.getOrderStatus(), MaintenanceOrderStatus.WAITING.getCode(),
                MaintenanceOrderStatus.ACCEPTED.getCode(), MaintenanceOrderStatus.SERVICING.getCode(),
                MaintenanceOrderStatus.COMPLETED.getCode(), order.getUserId());
            summary = maintenanceVo(order);
            if (ACCESS_STAGE_ASSIGNED_ACTIVE.equals(accessStage)) {
                fulfilmentPhone = order.getContactPhone();
                serviceAddress = order.getFullAddress();
            } else if (ACCESS_STAGE_AVAILABLE_PREVIEW.equals(accessStage)) {
                serviceAddress = order.getFullAddress();
                previewSkills = resolvePreviewSkills(technician, type, orderId, order.getCreateTime());
            }
        } else {
            DistAccessoryOrder order = accessoryOrderMapper.selectById(orderId);
            if (order == null || !"0".equals(order.getDelFlag())) {
                throw detailUnavailable();
            }
            String status = order.getOrderStatus() == null ? null : String.valueOf(order.getOrderStatus());
            accessStage = resolveDetailAccessStage(technician, userId, order.getTechnicianId(),
                status, String.valueOf(AccessoryOrderStatus.PAID.getCode()),
                String.valueOf(AccessoryOrderStatus.PAID.getCode()), String.valueOf(AccessoryOrderStatus.SHIPPED.getCode()),
                String.valueOf(AccessoryOrderStatus.COMPLETED.getCode()), order.getUserId());
            summary = accessoryVo(order);
            if (ACCESS_STAGE_ASSIGNED_ACTIVE.equals(accessStage)) {
                fulfilmentPhone = order.getReceiverPhone();
                serviceAddress = order.getReceiverAddress();
            } else if (ACCESS_STAGE_AVAILABLE_PREVIEW.equals(accessStage)) {
                serviceAddress = order.getReceiverAddress();
                previewSkills = resolvePreviewSkills(technician, type, orderId, order.getCreateTime());
            }
            paidAt = order.getPaidAt();
            accessoryItems = accessoryOrderItemMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrderItem>()
                .eq(DistAccessoryOrderItem::getOrderId, orderId)
                .orderByAsc(DistAccessoryOrderItem::getId));
        }

        if (previewSkills != null) {
            summary.setRequiredSkillCodes(new ArrayList<>(previewSkills));
        }
        List<TechnicianOrderVO> summaries = new ArrayList<>(List.of(summary));
        decorateMaintenanceRecords(summaries);
        return toDetailVO(summaries.get(0), accessStage, fulfilmentPhone, serviceAddress, paidAt, accessoryItems);
    }

    private String resolveDetailAccessStage(DistServiceTechnician technician, Long userId,
                                            Long assignedTechnicianId, String status, String availableStatus,
                                            String activeStatusOne, String activeStatusTwo, String completedStatus,
                                            Long orderUserId) {
        if (assignedTechnicianId == null) {
            if (!availableStatus.equals(status) || orderUserId == null || orderUserId.equals(userId)) {
                throw detailUnavailable();
            }
            return ACCESS_STAGE_AVAILABLE_PREVIEW;
        }
        if (!Objects.equals(technician.getId(), assignedTechnicianId)) {
            throw detailUnavailable();
        }
        if (completedStatus.equals(status)) {
            return ACCESS_STAGE_OWNED_HISTORY;
        }
        if (availableStatus.equals(status) || activeStatusOne.equals(status) || activeStatusTwo.equals(status)) {
            return ACCESS_STAGE_ASSIGNED_ACTIVE;
        }
        throw detailUnavailable();
    }

    /** 对预览详情重复执行待接列表与 claim 共用的接单资格检查。 */
    private Set<String> resolvePreviewSkills(DistServiceTechnician technician, String type, Long orderId, Date createTime) {
        if (!"AVAILABLE".equals(technician.getServiceStatus())) {
            throw detailUnavailable();
        }
        try {
            Set<String> requiredSkills = eligibilityService.resolveRequiredSkills(type, orderId);
            if (!TechnicianOrderEligibilityService.ORDER_ACCESSORY.equals(type)) {
                assertPriorityEligible(technician, type, orderId, createTime);
                technicianService.requireAssignable(technician.getId(), type, requiredSkills);
            }
            return requiredSkills;
        } catch (ServiceException exception) {
            // 技能配置、评分窗口和资格状态对订单预览统一表现为不可查看，避免借错误差异探测订单。
            throw detailUnavailable();
        }
    }

    private TechnicianOrderDetailVO toDetailVO(TechnicianOrderVO summary, String accessStage,
                                                String fulfilmentPhone, String serviceAddress, LocalDateTime paidAt,
                                                List<DistAccessoryOrderItem> accessoryItems) {
        TechnicianOrderDetailVO detail = new TechnicianOrderDetailVO();
        detail.setId(summary.getId());
        detail.setOrderType(summary.getOrderType());
        detail.setOrderNo(summary.getOrderNo());
        detail.setOrderStatus(summary.getOrderStatus());
        detail.setServiceName(summary.getServiceName());
        detail.setRequiredSkillCodes(summary.getRequiredSkillCodes());
        detail.setTotalAmount(summary.getTotalAmount());
        detail.setAppointmentDate(summary.getAppointmentDate());
        detail.setAppointmentTime(summary.getAppointmentTime());
        detail.setInstallationMethod(summary.getInstallationMethod());
        detail.setDeliveryMethod(summary.getDeliveryMethod());
        detail.setCompletedAt(summary.getCompletedAt());
        detail.setCreateTime(summary.getCreateTime());
        detail.setPaidAt(paidAt);
        detail.setAccessStage(accessStage);
        detail.setFulfilmentPhone(fulfilmentPhone);
        detail.setServiceAddress(serviceAddress);
        if (summary.getMaintenanceItems() != null) {
            detail.setMaintenanceItems(summary.getMaintenanceItems().stream().map(item -> {
                TechnicianOrderDetailVO.MaintenanceItemVO safeItem = new TechnicianOrderDetailVO.MaintenanceItemVO();
                safeItem.setServiceId(item.getServiceId());
                safeItem.setServiceName(item.getServiceName());
                safeItem.setPrice(item.getPrice());
                safeItem.setQuantity(item.getQuantity());
                safeItem.setEstimatedDuration(item.getEstimatedDuration());
                safeItem.setSubtotal(item.getSubtotal());
                return safeItem;
            }).toList());
        }
        if (accessoryItems != null) {
            detail.setAccessoryItems(accessoryItems.stream().map(item -> {
                TechnicianOrderDetailVO.AccessoryItemVO safeItem = new TechnicianOrderDetailVO.AccessoryItemVO();
                safeItem.setAccessoryId(item.getAccessoryId());
                safeItem.setAccessoryName(item.getAccessoryName());
                safeItem.setCategoryName(item.getCategoryName());
                safeItem.setPrice(item.getPrice());
                safeItem.setQuantity(item.getQuantity());
                safeItem.setTotalAmount(item.getTotalAmount());
                return safeItem;
            }).toList());
        }
        return detail;
    }

    private ServiceException detailUnavailable() {
        return new ServiceException(DETAIL_UNAVAILABLE_MESSAGE);
    }

    @Transactional(rollbackFor = Exception.class)
    public void claim(Long userId, String orderType, Long orderId) {
        DistServiceTechnician technician = requireAvailableTechnician(userId);
        String type = eligibilityService.normalizeOrderType(orderType);
        Set<String> requiredSkills = eligibilityService.resolveRequiredSkills(type, orderId);
        if (!TechnicianOrderEligibilityService.ORDER_ACCESSORY.equals(type)) {
            assertPriorityEligible(technician, type, orderId, findOrderCreateTime(type, orderId));
            technician = technicianService.requireAssignableForUpdate(technician.getId(), type, requiredSkills);
        }
        if (TechnicianOrderEligibilityService.ORDER_RESCUE.equals(type)) {
            // 救援自主抢单一次性完成技师归属与状态推进，防止车主取消抢在两步更新之间生效。
            rescueOrderService.claimAndAcceptByTechnician(orderId, technician.getId(), userId, technician.getName());
            return;
        }
        int rows;
        if (TechnicianOrderEligibilityService.ORDER_MAINTENANCE.equals(type)) {
            rows = maintenanceOrderMapper.update(null, new LambdaUpdateWrapper<DistMaintenanceOrder>()
                .eq(DistMaintenanceOrder::getId, orderId).eq(DistMaintenanceOrder::getDelFlag, "0")
                .eq(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.WAITING.getCode()).isNull(DistMaintenanceOrder::getTechnicianId)
                .isNotNull(DistMaintenanceOrder::getUserId).ne(DistMaintenanceOrder::getUserId, userId)
                // 维保自主接单即表示技师已经承接，必须与技师归属在同一条条件更新中推进到“待处理”。
                // 若只写 technicianId，车主端仍会按状态 0 显示“待接单”，并且在并发窗口内仍可能被取消或再次认领。
                .set(DistMaintenanceOrder::getTechnicianId, technician.getId())
                .set(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.ACCEPTED.getCode()));
        } else {
            rows = accessoryOrderMapper.update(null, new LambdaUpdateWrapper<DistAccessoryOrder>()
                .eq(DistAccessoryOrder::getId, orderId).eq(DistAccessoryOrder::getDelFlag, "0")
                .eq(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.PAID.getCode()).isNull(DistAccessoryOrder::getTechnicianId)
                .isNotNull(DistAccessoryOrder::getUserId).ne(DistAccessoryOrder::getUserId, userId)
                // 技师领取配送单即表示已出库配送，必须同步进入 App 可见的“已发货”状态。
                .set(DistAccessoryOrder::getTechnicianId, technician.getId())
                .set(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.SHIPPED.getCode())
                .set(DistAccessoryOrder::getShippedAt, LocalDateTime.now()));
        }
        if (rows != 1) {
            throw new ServiceException("订单不可承接、已被其他技师承接或状态已变化，请刷新后重试");
        }
    }

    public IPage<TechnicianOrderVO> listCompleted(Long userId, TechnicianOrderQueryDTO query) {
        DistServiceTechnician technician = technicianService.requireApprovedByUserId(userId);
        List<TechnicianOrderVO> records = new ArrayList<>();
        rescueOrderMapper.selectList(new LambdaQueryWrapper<DistRescueOrder>().eq(DistRescueOrder::getDelFlag, "0")
                .eq(DistRescueOrder::getTechnicianId, technician.getId()).eq(DistRescueOrder::getOrderStatus, RescueOrderStatus.COMPLETED.getCode()))
            .forEach(order -> records.add(rescueVo(order)));
        maintenanceOrderMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrder>().eq(DistMaintenanceOrder::getDelFlag, "0")
                .eq(DistMaintenanceOrder::getTechnicianId, technician.getId()).eq(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.COMPLETED.getCode()))
            .forEach(order -> records.add(maintenanceVo(order)));
        accessoryOrderMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrder>().eq(DistAccessoryOrder::getDelFlag, "0")
                .eq(DistAccessoryOrder::getTechnicianId, technician.getId()).eq(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.COMPLETED.getCode()))
            .forEach(order -> records.add(accessoryVo(order)));
        decorateMaintenanceRecords(records);
        sanitizeMaintenanceServiceDescriptions(records);
        records.sort(Comparator.comparing(TechnicianOrderVO::getCompletedAt, Comparator.nullsLast(Comparator.reverseOrder())));
        return page(records, query);
    }

    /**
     * Available orders disappear after a successful claim.  Return the
     * technician's non-final orders separately so the App can continue the
     * confirmation and fulfilment workflow after a refresh.
     */
    public IPage<TechnicianOrderVO> listActive(Long userId, TechnicianOrderQueryDTO query) {
        DistServiceTechnician technician = technicianService.requireApprovedByUserId(userId);
        List<TechnicianOrderVO> records = new ArrayList<>();
        rescueOrderMapper.selectList(new LambdaQueryWrapper<DistRescueOrder>().eq(DistRescueOrder::getDelFlag, "0")
                .eq(DistRescueOrder::getTechnicianId, technician.getId())
                .notIn(DistRescueOrder::getOrderStatus, RescueOrderStatus.COMPLETED.getCode(), RescueOrderStatus.CANCELLED.getCode()))
            .forEach(order -> records.add(rescueVo(order)));
        maintenanceOrderMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrder>().eq(DistMaintenanceOrder::getDelFlag, "0")
                .eq(DistMaintenanceOrder::getTechnicianId, technician.getId())
                .notIn(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.COMPLETED.getCode(), MaintenanceOrderStatus.CANCELLED.getCode()))
            .forEach(order -> records.add(maintenanceVo(order)));
        accessoryOrderMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrder>().eq(DistAccessoryOrder::getDelFlag, "0")
                .eq(DistAccessoryOrder::getTechnicianId, technician.getId())
                .in(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.PAID.getCode(), AccessoryOrderStatus.SHIPPED.getCode()))
            .forEach(order -> records.add(accessoryVo(order)));
        decorateMaintenanceRecords(records);
        sanitizeMaintenanceServiceDescriptions(records);
        records.sort(Comparator.comparing(TechnicianOrderVO::getCreateTime, Comparator.nullsLast(Comparator.naturalOrder())));
        return page(records, query);
    }

    private void appendIfQualified(List<TechnicianOrderVO> records, DistServiceTechnician technician, BigDecimal liveRating,
                                   String type, Long orderId, Date createTime, java.util.function.Supplier<TechnicianOrderVO> supplier) {
        try {
            assertPriorityEligible(liveRating, type, orderId, createTime);
            Set<String> requiredSkills = eligibilityService.resolveRequiredSkills(type, orderId);
            // 可见列表必须使用与真正领取相同的服务域、审核状态和具体技能校验。
            technicianService.requireAssignable(technician.getId(), type, requiredSkills);
            TechnicianOrderVO order = supplier.get();
            order.setRequiredSkillCodes(new ArrayList<>(requiredSkills));
            records.add(order);
        } catch (ServiceException exception) {
            // Keep the incomplete order out of the claim queue, but make the
            // configuration/data problem observable instead of disappearing
            // silently from every technician's screen.
            log.warn("Technician order is not eligible for claiming, type={}, id={}, reason={}",
                type, orderId, exception.getMessage());
        }
    }

    private BigDecimal liveRating(Long technicianId) {
        if (technicianId == null) {
            return BigDecimal.ZERO;
        }
        var performance = technicianService.getLivePerformance(technicianId);
        return priorityPolicy.normalizeRating(performance == null ? null : performance.getRating());
    }

    private void assertPriorityEligible(DistServiceTechnician technician, String type, Long orderId, Date createTime) {
        assertPriorityEligible(liveRating(technician.getId()), type, orderId, createTime);
    }

    private void assertPriorityEligible(BigDecimal rating, String type, Long orderId, Date createTime) {
        LocalDateTime now = LocalDateTime.now();
        if (createTime == null) {
            log.warn("技师订单缺少创建时间，按超时订单处理，type={}, orderId={}", type, orderId);
        }
        if (!priorityPolicy.canClaim(rating, createTime, now)) {
            BigDecimal required = priorityPolicy.requiredRating(createTime, now);
            throw new ServiceException("当前订单优先向均分 " + required.stripTrailingZeros().toPlainString()
                + " 分及以上技师开放，请稍后再试");
        }
    }

    private Date findOrderCreateTime(String type, Long orderId) {
        if (TechnicianOrderEligibilityService.ORDER_RESCUE.equals(type)) {
            DistRescueOrder order = rescueOrderMapper.selectById(orderId);
            return order == null ? null : order.getCreateTime();
        }
        DistMaintenanceOrder order = maintenanceOrderMapper.selectById(orderId);
        return order == null ? null : order.getCreateTime();
    }

    /**
     * 校验维保、救援和配件订单当前是否仍可执行首次派单。
     *
     * <p>状态 0 同时覆盖“尚未派单”和“已派单等待技师确认”两个业务阶段，必须结合
     * {@code technician_id} 判断。配件订单则以状态 1（已付款）和空 {@code technician_id}
     * 表示待分配。后台不提供隐式改派，因此已有技师时不能再次返回候选人或覆盖原技师。</p>
     */
    private String assertDispatchable(String type, Long orderId) {
        boolean dispatchable;
        String orderNo;
        if (TechnicianOrderEligibilityService.ORDER_MAINTENANCE.equals(type)) {
            DistMaintenanceOrder order = orderId == null ? null : maintenanceOrderMapper.selectById(orderId);
            dispatchable = order != null && "0".equals(order.getDelFlag())
                && MaintenanceOrderStatus.WAITING.getCode().equals(order.getOrderStatus())
                && order.getTechnicianId() == null;
            orderNo = order == null ? null : order.getOrderNo();
        } else if (TechnicianOrderEligibilityService.ORDER_RESCUE.equals(type)) {
            DistRescueOrder order = orderId == null ? null : rescueOrderMapper.selectById(orderId);
            dispatchable = order != null && "0".equals(order.getDelFlag())
                && RescueOrderStatus.PENDING.getCode().equals(order.getOrderStatus())
                && order.getTechnicianId() == null;
            orderNo = order == null ? null : order.getOrderNo();
        } else {
            DistAccessoryOrder order = orderId == null ? null : accessoryOrderMapper.selectById(orderId);
            dispatchable = order != null && "0".equals(order.getDelFlag())
                && AccessoryOrderStatus.PAID.getCode().equals(order.getOrderStatus())
                && order.getTechnicianId() == null;
            orderNo = order == null ? null : order.getOrderNo();
        }
        if (!dispatchable) {
            throw new ServiceException("订单已派给技师或状态已变化，请刷新后查看");
        }
        return orderNo;
    }

    private List<ServiceTechnicianCandidateVO> toCandidateVOs(List<DistServiceTechnician> technicians) {
        return technicians.stream()
            .map(item -> new ServiceTechnicianCandidateVO(item.getId(), item.getName(), item.getPhone()))
            .toList();
    }

    /**
     * 规范化完工资料并校验对象键归属。
     *
     * <p>图片由通用上传接口按当前技师账号归档；完工时再次校验键前缀，防止客户端伪造其他账号的
     * 公开对象键写入订单。空图片集合继续保存为 {@code null}，兼容历史数据库字段口径。</p>
     */
    private CompletionEvidence normalizeCompletionEvidence(Long userId, TechnicianOrderCompleteDTO completion) {
        List<String> sourceImages = completion == null || completion.getCompletionImages() == null
            ? List.of() : completion.getCompletionImages();
        if (sourceImages.size() > MAX_COMPLETION_IMAGES) {
            throw new ServiceException("完工图片最多上传 3 张");
        }

        String expectedPrefix = COMPLETION_IMAGE_FOLDER + "/" + userId + "/";
        Set<String> uniqueImages = new LinkedHashSet<>();
        for (String sourceImage : sourceImages) {
            String objectKey = sourceImage == null ? "" : sourceImage.trim();
            if (objectKey.isEmpty()) {
                throw new ServiceException("完工图片不能为空");
            }
            if (!objectKey.startsWith(expectedPrefix)) {
                throw new ServiceException("完工图片不属于当前技师");
            }
            if (!uniqueImages.add(objectKey)) {
                throw new ServiceException("完工图片不能重复");
            }
        }

        String remark = completion == null || completion.getCompletionRemark() == null
            ? null : completion.getCompletionRemark().trim();
        if (remark != null && remark.isEmpty()) {
            remark = null;
        }
        if (remark != null && remark.length() > 500) {
            throw new ServiceException("完工备注不能超过 500 个字符");
        }
        if (uniqueImages.isEmpty()) {
            return new CompletionEvidence(null, remark);
        }
        try {
            return new CompletionEvidence(objectMapper.writeValueAsString(new ArrayList<>(uniqueImages)), remark);
        } catch (JsonProcessingException exception) {
            throw new ServiceException("完工图片保存失败");
        }
    }

    private String normalizeDispatchType(String type) {
        String value = type == null ? null : type.trim().toUpperCase(Locale.ROOT);
        if (!TechnicianOrderEligibilityService.ORDER_MAINTENANCE.equals(value)
            && !TechnicianOrderEligibilityService.ORDER_RESCUE.equals(value)
            && !TechnicianOrderEligibilityService.ORDER_ACCESSORY.equals(value)) {
            throw new ServiceException("订单类型仅支持 MAINTENANCE、RESCUE 或 ACCESSORY");
        }
        return value;
    }

    private String normalizeCompletionType(String type) {
        String value = type == null ? null : type.trim().toUpperCase(Locale.ROOT);
        if (!TechnicianOrderEligibilityService.ORDER_MAINTENANCE.equals(value)
            && !TechnicianOrderEligibilityService.ORDER_RESCUE.equals(value)
            && !TechnicianOrderEligibilityService.ORDER_ACCESSORY.equals(value)) {
            throw new ServiceException("完成订单类型仅支持 MAINTENANCE、RESCUE 或 ACCESSORY");
        }
        return value;
    }

    private record CompletionEvidence(String images, String remark) {
    }

    private DistServiceTechnician requireAvailableTechnician(Long userId) {
        DistServiceTechnician technician = technicianService.requireApprovedByUserId(userId);
        if (!"AVAILABLE".equals(technician.getServiceStatus())) {
            throw new ServiceException("当前技师未开启接单状态");
        }
        return technician;
    }

    private IPage<TechnicianOrderVO> page(List<TechnicianOrderVO> records, TechnicianOrderQueryDTO query) {
        int pageNum = PageUtils.normalizePageNum(query == null ? null : query.getPageNum());
        int pageSize = PageUtils.normalizePageSize(query == null ? null : query.getPageSize(), 10, 100);
        int from = Math.min((pageNum - 1) * pageSize, records.size());
        int to = Math.min(from + pageSize, records.size());
        Page<TechnicianOrderVO> page = new Page<>(pageNum, pageSize, records.size());
        page.setRecords(records.subList(from, to));
        return page;
    }

    private TechnicianOrderVO rescueVo(DistRescueOrder order) {
        TechnicianOrderVO value = base(order.getId(), TechnicianOrderEligibilityService.ORDER_RESCUE,
            order.getOrderNo(), order.getOrderStatus(), order.getServiceName(), order.getTotalAmount(), order.getCreateTime());
        value.setCompletedAt(order.getFinishTime());
        return value;
    }

    /** 待接订单卡片需要显示服务地点；联系人姓名和电话仍不进入订单列表。 */
    private TechnicianOrderVO rescuePreviewVo(DistRescueOrder order) {
        TechnicianOrderVO value = rescueVo(order);
        value.setFullAddress(order.getFullAddress());
        return value;
    }

    private TechnicianOrderVO maintenanceVo(DistMaintenanceOrder order) {
        TechnicianOrderVO value = base(order.getId(), TechnicianOrderEligibilityService.ORDER_MAINTENANCE,
            order.getOrderNo(), order.getOrderStatus(), null, order.getTotalAmount(), order.getCreateTime());
        value.setAppointmentDate(order.getAppointmentDate());
        value.setAppointmentTime(order.getAppointmentTime());
        value.setCompletedAt(order.getFinishTime());
        return value;
    }

    private TechnicianOrderVO maintenancePreviewVo(DistMaintenanceOrder order) {
        TechnicianOrderVO value = maintenanceVo(order);
        value.setFullAddress(order.getFullAddress());
        return value;
    }

    /**
     * 技师工作台一次会混合展示维保、救援和配件订单。这里只提取维保订单 ID 后批量读取冻结明细和
     * 当前申请，避免每张维保卡片分别触发两次查询。无历史明细或无待确认申请时分别返回空数组和 null。
     */
    private void decorateMaintenanceRecords(List<TechnicianOrderVO> records) {
        List<Long> maintenanceOrderIds = records.stream()
            .filter(item -> TechnicianOrderEligibilityService.ORDER_MAINTENANCE.equals(item.getOrderType()))
            .map(TechnicianOrderVO::getId)
            .toList();
        if (maintenanceOrderIds.isEmpty()) {
            return;
        }
        Map<Long, List<com.ruoyi.server.entity.domain.DistMaintenanceOrderItem>> itemMap =
            maintenanceOrderService.listOrderItems(maintenanceOrderIds);
        Map<Long, com.ruoyi.server.entity.vo.MaintenanceAppointmentChangeVO> pendingMap =
            appointmentChangeService.mapPending(maintenanceOrderIds);
        records.stream()
            .filter(item -> TechnicianOrderEligibilityService.ORDER_MAINTENANCE.equals(item.getOrderType()))
            .forEach(item -> {
                item.setMaintenanceItems(itemMap.getOrDefault(item.getId(), List.of()).stream()
                    .map(orderItem -> AppMaintenanceVO.OrderItemVO.builder()
                        .serviceId(orderItem.getServiceId()).serviceName(orderItem.getServiceName())
                        .serviceDesc(orderItem.getServiceDesc()).price(orderItem.getPrice())
                        .quantity(orderItem.getQuantity()).estimatedDuration(orderItem.getEstimatedDuration())
                        .subtotal(orderItem.getSubtotal()).build())
                    .toList());
                item.setPendingAppointmentChange(pendingMap.get(item.getId()));
            });
    }

    /** 服务描述是自由文本，列表页并不使用；只保留订单冻结服务项的结构化名称与价格等字段。 */
    private void sanitizeMaintenanceServiceDescriptions(List<TechnicianOrderVO> records) {
        records.stream()
            .filter(item -> TechnicianOrderEligibilityService.ORDER_MAINTENANCE.equals(item.getOrderType()))
            .filter(item -> item.getMaintenanceItems() != null)
            .forEach(item -> item.getMaintenanceItems().forEach(serviceItem -> serviceItem.setServiceDesc(null)));
    }

    /** 待接订单不含改期自由文本，防止用户在说明中填写个人信息。 */
    private void sanitizeAvailablePreviewText(List<TechnicianOrderVO> records) {
        records.stream()
            .filter(item -> TechnicianOrderEligibilityService.ORDER_MAINTENANCE.equals(item.getOrderType()))
            .forEach(item -> item.setPendingAppointmentChange(null));
    }

    private TechnicianOrderVO accessoryVo(DistAccessoryOrder order) {
        TechnicianOrderVO value = base(order.getId(), TechnicianOrderEligibilityService.ORDER_ACCESSORY,
            order.getOrderNo(), String.valueOf(order.getOrderStatus()), null, order.getPayAmount(), order.getCreateTime());
        value.setInstallationMethod(order.getInstallationMethod());
        value.setDeliveryMethod(order.getDeliveryMethod());
        value.setCompletedAt(order.getCompletedAt());
        return value;
    }

    private TechnicianOrderVO accessoryPreviewVo(DistAccessoryOrder order) {
        TechnicianOrderVO value = accessoryVo(order);
        value.setFullAddress(order.getReceiverAddress());
        return value;
    }

    private TechnicianOrderVO base(Long id, String type, String no, String status, String serviceName,
                                   java.math.BigDecimal amount, java.util.Date createTime) {
        TechnicianOrderVO value = new TechnicianOrderVO();
        value.setId(id); value.setOrderType(type); value.setOrderNo(no); value.setOrderStatus(status); value.setServiceName(serviceName);
        value.setTotalAmount(amount);
        value.setCreateTime(createTime == null ? null : LocalDateTime.ofInstant(createTime.toInstant(), ZoneId.systemDefault()));
        return value;
    }
}
