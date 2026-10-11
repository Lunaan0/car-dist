package com.ruoyi.server.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.DistRescueOrder;
import com.ruoyi.server.entity.domain.DistRescueOrderProgress;
import com.ruoyi.server.entity.domain.DistRescueService;
import com.ruoyi.server.entity.domain.DistServiceTechnician;
import com.ruoyi.server.enums.RescueOrderStatus;
import com.ruoyi.server.enums.ServiceTechnicianSkill;
import com.ruoyi.server.mapper.DistRescueOrderMapper;
import com.ruoyi.server.mapper.DistRescueOrderProgressMapper;
import com.ruoyi.server.mapper.DistServiceTechnicianMapper;
import com.ruoyi.server.service.IDistBusinessAttributionSnapshotService;
import com.ruoyi.server.service.OwnerSalesmanAttributionService;
import com.ruoyi.server.service.ServiceOrderNotificationService;
import com.ruoyi.server.service.IBusinessOutboxService;
import com.ruoyi.server.mq.BusinessEventRouting;

import com.ruoyi.server.service.IDistRescueOrderService;
import com.ruoyi.server.service.IDistRescueService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * <p>
 * 救援订单 服务实现类
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
@Service
@RequiredArgsConstructor
public class DistRescueOrderServiceImpl extends ServiceImpl<DistRescueOrderMapper, DistRescueOrder> implements IDistRescueOrderService {

    private static final String DEL_FLAG_NORMAL = "0";

    private final IDistRescueService distRescueServiceService;
    private final DistRescueOrderProgressMapper distRescueOrderProgressMapper;
    private final DistServiceTechnicianMapper distServiceTechnicianMapper;
    private final IDistBusinessAttributionSnapshotService attributionSnapshotService;
    private final ServiceOrderNotificationService serviceOrderNotificationService;
    /** 救援完工事实与支付事实可能先后发生，交给财务消费者按订单定点收敛。 */
    private IBusinessOutboxService outboxService;

    @Autowired
    void setOutboxService(IBusinessOutboxService outboxService) {
        this.outboxService = outboxService;
    }


    @Override
    @Transactional(rollbackFor = Exception.class)
    public DistRescueOrder createAppOrder(Long distUserId,
                                          String contactName,
                                          String contactPhone,
                                          Long serviceId,
                                          String faultDesc,
                                          BigDecimal longitude,
                                          BigDecimal latitude,
                                          String fullAddress) {
        if (distUserId == null) {
            throw new ServiceException("当前登录状态已失效，请重新登录");
        }
        OwnerSalesmanAttributionService.ResolvedAttribution attribution =
            attributionSnapshotService.resolveOwnerOrderAttribution(distUserId, null);
        if (serviceId == null) {
            throw new ServiceException("请选择救援服务");
        }
        if (StringUtils.isBlank(fullAddress)) {
            throw new ServiceException("救援地址不能为空");
        }
        if (StringUtils.isBlank(contactName)) {
            throw new ServiceException("联系人姓名不能为空");
        }
        if (StringUtils.isBlank(contactPhone)) {
            throw new ServiceException("联系人手机号不能为空");
        }

        DistRescueService service = distRescueServiceService.getOne(new LambdaQueryWrapper<DistRescueService>()
            .eq(DistRescueService::getId, serviceId)
            .eq(DistRescueService::getStatus, "0")
            .last("limit 1"));
        if (service == null) {
            throw new ServiceException("所选救援服务不存在或已停用");
        }
        String requiredSkillCodes = normalizeRequiredSkills(service.getRequiredSkillCodes());

        DistRescueOrder order = new DistRescueOrder()
            .setOrderNo(generateOrderNo())
            .setUserId(distUserId)
            .setServiceId(service.getId())
            .setServiceName(service.getServiceName())
            .setRequiredSkillCodes(requiredSkillCodes)
            .setFaultDesc(faultDesc)
            .setLongitude(longitude)
            .setLatitude(latitude)
            // 门店订单中心和收益归属必须在创建时冻结，不依赖后续技师派单或转店。
            .setStoreId(attribution.storeId())
            .setFullAddress(fullAddress)
            .setContactName(contactName)
            .setContactPhone(contactPhone)
            .setTotalAmount(service.getStartPrice() == null ? BigDecimal.ZERO : service.getStartPrice())
            .setCostAmount(service.getStartCost() == null ? null : service.getStartCost())
            // 当前道路救援按服务项固定收费，里程只用于定位与预计到达时间，
            // 不参与订单收入或直接成本；保留该快照字段为 0 以兼容历史数据结构。
            .setUnitCostRate(BigDecimal.ZERO)
            .setPayStatus("0")
            .setOrderStatus(RescueOrderStatus.PENDING.getCode())
            .setReviewed("0")
            .setReviewDeleted("0")
            .setAdminReviewDeleted("0")
            .setDelFlag(DEL_FLAG_NORMAL);
        if (!save(order)) {
            throw new ServiceException("提交道路救援失败");
        }

        DistRescueOrderProgress progress = new DistRescueOrderProgress()
            .setOrderId(order.getId())
            .setProgressStatus(RescueOrderStatus.PENDING.getCode())
            .setProgressDesc("用户已提交道路救援申请，等待平台确认")
            .setOperatorId(distUserId)
            .setOperatorName(contactName);
        if (distRescueOrderProgressMapper.insert(progress) != 1) {
            throw new ServiceException("保存救援进度失败");
        }
        attributionSnapshotService.captureOwnerAttribution(
            "after_sale", "rescue_order_commission", order.getId(), order.getOrderNo(),
            distUserId, attribution
        );
        serviceOrderNotificationService.appendRescueEvent(
            order, "created", RescueOrderStatus.PENDING.getText(), false);
        return order;
    }

    @Override
    public List<DistRescueOrder> listAppOrders(Long distUserId) {
        if (distUserId == null) {
            throw new ServiceException("当前登录状态已失效，请重新登录");
        }
        return list(new LambdaQueryWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getUserId, distUserId)
            .eq(DistRescueOrder::getDelFlag, DEL_FLAG_NORMAL)
            .orderByDesc(DistRescueOrder::getId));
    }

    @Override
    public DistRescueOrder getAppOrderDetail(Long distUserId, Long orderId) {
        if (distUserId == null) {
            throw new ServiceException("当前登录状态已失效，请重新登录");
        }
        DistRescueOrder order = getOne(new LambdaQueryWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getId, orderId)
            .eq(DistRescueOrder::getUserId, distUserId)
            .eq(DistRescueOrder::getDelFlag, DEL_FLAG_NORMAL)
            .last("limit 1"));
        if (order == null) {
            throw new ServiceException("救援订单不存在");
        }
        return order;
    }

    @Override
    public List<DistRescueOrderProgress> listOrderProgress(Long orderId) {
        return distRescueOrderProgressMapper.selectList(new LambdaQueryWrapper<DistRescueOrderProgress>()
            .eq(DistRescueOrderProgress::getOrderId, orderId)
            .orderByAsc(DistRescueOrderProgress::getId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignTechnician(Long orderId, Long technicianId) {
        requireNoActiveRescueOrder(technicianId);
        if (!update(new LambdaUpdateWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getId, orderId)
            .eq(DistRescueOrder::getDelFlag, DEL_FLAG_NORMAL)
            .eq(DistRescueOrder::getOrderStatus, RescueOrderStatus.PENDING.getCode())
            .isNull(DistRescueOrder::getTechnicianId)
            // 门店归属由订单来源预先固化；派单只变更承接人，避免技师转店或独立接单改变门店业绩。
            .set(DistRescueOrder::getTechnicianId, technicianId))) {
            throw new ServiceException("订单已派给技师或状态已变化，请刷新后查看");
        }
        clearPreviousLocation(technicianId);
        serviceOrderNotificationService.appendRescueEvent(
            requireOrder(orderId), "assigned", "已派工", false, "created");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void claimAndAcceptByTechnician(Long orderId, Long technicianId, Long operatorId, String operatorName) {
        requireNoActiveRescueOrder(technicianId);
        if (!update(new LambdaUpdateWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getId, orderId)
            .eq(DistRescueOrder::getDelFlag, DEL_FLAG_NORMAL)
            .eq(DistRescueOrder::getOrderStatus, RescueOrderStatus.PENDING.getCode())
            .isNull(DistRescueOrder::getTechnicianId)
            // 自主抢单不允许承接自己创建的救援订单，且在数据库条件中再次校验。
            .isNotNull(DistRescueOrder::getUserId)
            .ne(DistRescueOrder::getUserId, operatorId)
            .set(DistRescueOrder::getTechnicianId, technicianId)
            .set(DistRescueOrder::getOrderStatus, RescueOrderStatus.ON_THE_WAY.getCode()))) {
            throw new ServiceException("订单不可承接、已被其他技师承接或状态已变化，请刷新后重试");
        }
        clearPreviousLocation(technicianId);
        appendProgress(orderId, RescueOrderStatus.ON_THE_WAY, "救援技师已接单，正在赶往现场", operatorId, operatorName);
        serviceOrderNotificationService.appendRescueEvent(
            requireOrder(orderId), "on-the-way", RescueOrderStatus.ON_THE_WAY.getText(), false,
            "created", "assigned");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void acceptByTechnician(Long orderId, Long technicianId, Long operatorId, String operatorName) {
        transitionForTechnician(orderId, technicianId, RescueOrderStatus.PENDING,
            RescueOrderStatus.ON_THE_WAY, operatorId, operatorName, "救援技师已接单，正在赶往现场");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void startByTechnician(Long orderId, Long technicianId, Long operatorId, String operatorName) {
        transitionForTechnician(orderId, technicianId, RescueOrderStatus.ON_THE_WAY,
            RescueOrderStatus.RESCUING, operatorId, operatorName, "救援技师已到达现场，开始救援");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completeByTechnician(Long orderId, Long technicianId, Long operatorId, String operatorName,
                                     String completionImages, String completionRemark) {
        if (!update(new LambdaUpdateWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getId, orderId)
            .eq(DistRescueOrder::getTechnicianId, technicianId)
            // 必须先由承接技师确认到达，将订单推进到“救援中”，才能完成服务。
            // 技师归属和当前状态同时作为更新条件，避免绕过到达确认或重复结单。
            .eq(DistRescueOrder::getOrderStatus, RescueOrderStatus.RESCUING.getCode())
            .set(DistRescueOrder::getOrderStatus, RescueOrderStatus.COMPLETED.getCode())
            .set(DistRescueOrder::getFinishTime, LocalDateTime.now())
            .set(DistRescueOrder::getCompletionImages, completionImages)
            .set(DistRescueOrder::getCompletionRemark, completionRemark))) {
            throw new ServiceException("当前救援订单无法完工");
        }
        appendCompletionIncomeEvent(orderId);
        appendProgress(orderId, RescueOrderStatus.COMPLETED, "道路救援已完成", operatorId, operatorName);
        serviceOrderNotificationService.appendRescueEvent(
            requireOrder(orderId), "completed", RescueOrderStatus.COMPLETED.getText(), true,
            "created", "assigned", "on-the-way", "rescuing");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completeFromAfterSale(Long orderId, String operatorName) {
        DistRescueOrder order = requireOrder(orderId);
        RescueOrderStatus current = RescueOrderStatus.fromCode(order.getOrderStatus());
        if (current != RescueOrderStatus.RESCUING) {
            throw new ServiceException("仅救援中的订单可以完工");
        }
        if (!update(new LambdaUpdateWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getId, orderId)
            .eq(DistRescueOrder::getOrderStatus, current.getCode())
            .set(DistRescueOrder::getOrderStatus, RescueOrderStatus.COMPLETED.getCode())
            .set(DistRescueOrder::getFinishTime, LocalDateTime.now()))) {
            throw new ServiceException("救援订单状态已变化，请刷新后重试");
        }
        appendCompletionIncomeEvent(orderId);
        appendProgress(orderId, RescueOrderStatus.COMPLETED, "道路救援已由售后确认完工", null, operatorName);
        serviceOrderNotificationService.appendRescueEvent(
            requireOrder(orderId), "completed", RescueOrderStatus.COMPLETED.getText(), true,
            "created", "assigned", "on-the-way", "rescuing");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DistRescueOrder advanceFromAdmin(Long orderId, Long operatorId, String operatorName) {
        DistRescueOrder order = requireOrder(orderId);
        if (order.getTechnicianId() == null) {
            throw new ServiceException("请先为救援订单指派接单技师");
        }
        RescueOrderStatus current = RescueOrderStatus.fromCode(order.getOrderStatus());
        if (current == null) {
            throw new ServiceException("救援订单状态无效，无法推进");
        }
        switch (current) {
            case PENDING -> transitionForTechnician(orderId, order.getTechnicianId(),
                RescueOrderStatus.PENDING, RescueOrderStatus.ON_THE_WAY,
                operatorId, operatorName, "后台已确认派单，救援技师正在赶往现场");
            case ON_THE_WAY -> transitionForTechnician(orderId, order.getTechnicianId(),
                RescueOrderStatus.ON_THE_WAY, RescueOrderStatus.RESCUING,
                operatorId, operatorName, "救援技师已到达现场，开始实施救援");
            case RESCUING -> completeByTechnician(orderId, order.getTechnicianId(), operatorId, operatorName, null, null);
            case COMPLETED, CANCELLED -> throw new ServiceException("当前救援订单已处于终态，无法继续推进");
        }
        return requireOrder(orderId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DistRescueOrder advanceFromStore(Long orderId, String expectedStatus,
                                             Long operatorId, String operatorName) {
        if (StringUtils.isBlank(expectedStatus)) {
            throw new ServiceException("订单状态不能为空，请刷新后重试");
        }
        DistRescueOrder snapshot = requireOrder(orderId);
        if (!expectedStatus.equals(snapshot.getOrderStatus())) {
            throw new ServiceException("救援订单状态已变化，请刷新后重试");
        }
        RescueOrderStatus current = RescueOrderStatus.fromCode(expectedStatus);
        if (current == null || current == RescueOrderStatus.PENDING) {
            throw new ServiceException(current == RescueOrderStatus.PENDING
                ? "请等待技师确认接单" : "救援订单状态无效，无法推进");
        }
        if (snapshot.getTechnicianId() == null) {
            throw new ServiceException("救援订单缺少接单技师，无法推进");
        }
        if (current == RescueOrderStatus.ON_THE_WAY) {
            transitionForTechnician(orderId, snapshot.getTechnicianId(), current,
                RescueOrderStatus.RESCUING, operatorId, operatorName,
                "救援技师已到达现场，开始实施救援");
        } else if (current == RescueOrderStatus.RESCUING) {
            completeByTechnician(orderId, snapshot.getTechnicianId(), operatorId, operatorName, null, null);
        } else {
            throw new ServiceException("当前救援订单已处于终态，无法继续推进");
        }
        return requireOrder(orderId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelAppOrder(Long distUserId, Long orderId, String reason) {
        DistRescueOrder order = getAppOrderDetail(distUserId, orderId);
        cancelOrder(order, reason, false, distUserId, order.getContactName(), false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelFromAfterSale(Long orderId, String reason) {
        cancelOrder(requireOrder(orderId), reason, true, null, SecurityUtils.getUsername(), false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelFromStore(Long orderId, String reason) {
        if (StringUtils.isBlank(reason)) {
            throw new ServiceException("取消原因不能为空");
        }
        cancelOrder(requireOrder(orderId), reason.trim(), false, null, SecurityUtils.getUsername(), true);
    }

    @Override
    public boolean isCompletedStatus(String status) {
        return RescueOrderStatus.COMPLETED.getCode().equals(status);
    }

    @Override
    public boolean isCancelledStatus(String status) {
        return RescueOrderStatus.CANCELLED.getCode().equals(status);
    }

    private void appendCompletionIncomeEvent(Long orderId) {
        if (outboxService != null) {
            DistRescueOrder completed = getById(orderId);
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
            outboxService.append("rescue_order", orderId, BusinessEventRouting.RESCUE_ORDER_COMPLETED,
                BusinessEventRouting.RESCUE_ORDER_COMPLETED + ":" + orderId,
                payload);
        }
    }

    private void transitionForTechnician(Long orderId, Long technicianId, RescueOrderStatus expected,
                                         RescueOrderStatus target, Long operatorId, String operatorName,
                                         String progressDesc) {
        if (!update(new LambdaUpdateWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getId, orderId)
            .eq(DistRescueOrder::getTechnicianId, technicianId)
            .eq(DistRescueOrder::getOrderStatus, expected.getCode())
            .set(DistRescueOrder::getOrderStatus, target.getCode()))) {
            throw new ServiceException("救援订单已被改派或状态已变化，请刷新后重试");
        }
        appendProgress(orderId, target, progressDesc, operatorId, operatorName);
        DistRescueOrder order = requireOrder(orderId);
        if (target == RescueOrderStatus.ON_THE_WAY) {
            serviceOrderNotificationService.appendRescueEvent(
                order, "on-the-way", target.getText(), false, "created", "assigned");
        } else if (target == RescueOrderStatus.RESCUING) {
            serviceOrderNotificationService.appendRescueEvent(
                order, "rescuing", target.getText(), false, "created", "assigned", "on-the-way");
        }
    }

    private void cancelOrder(DistRescueOrder order, String reason, boolean allowRescuing,
                             Long operatorId, String operatorName, boolean requireUnassigned) {
        RescueOrderStatus current = RescueOrderStatus.fromCode(order.getOrderStatus());
        // 车主只能在技师尚未接单的“待接单”阶段撤销。技师接单会以同一状态条件
        // 原子推进到“赶来中”，因此取消与接单并发时只有一个操作能够成功。
        // 售后人员保留对“赶来中/救援中”异常工单的处置权限，不受车主规则限制。
        boolean cancellable = current == RescueOrderStatus.PENDING
            || (allowRescuing && (current == RescueOrderStatus.ON_THE_WAY || current == RescueOrderStatus.RESCUING));
        if (!cancellable) {
            throw new ServiceException("当前救援订单无法取消");
        }
        String normalizedReason = reason == null ? null : reason.trim();
        if (!update(new LambdaUpdateWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getId, order.getId())
            .eq(DistRescueOrder::getOrderStatus, current.getCode())
            .isNull(requireUnassigned, DistRescueOrder::getTechnicianId)
            .set(DistRescueOrder::getOrderStatus, RescueOrderStatus.CANCELLED.getCode())
            .set(DistRescueOrder::getCancelReason, normalizedReason))) {
            throw new ServiceException("救援订单状态已变化，请刷新后重试");
        }
        appendProgress(order.getId(), RescueOrderStatus.CANCELLED,
            "道路救援已取消：" + normalizedReason, operatorId, operatorName);
        serviceOrderNotificationService.appendRescueEvent(
            requireOrder(order.getId()), "cancelled", RescueOrderStatus.CANCELLED.getText(), true,
            "created", "assigned", "on-the-way", "rescuing");
    }

    private void appendProgress(Long orderId, RescueOrderStatus status, String description,
                                Long operatorId, String operatorName) {
        DistRescueOrderProgress progress = new DistRescueOrderProgress()
            .setOrderId(orderId)
            .setProgressStatus(status.getCode())
            .setProgressDesc(description)
            .setOperatorId(operatorId)
            .setOperatorName(operatorName);
        if (distRescueOrderProgressMapper.insert(progress) != 1) {
            throw new ServiceException("保存救援进度失败");
        }
    }

    private DistRescueOrder requireOrder(Long orderId) {
        DistRescueOrder order = getById(orderId);
        if (order == null || !DEL_FLAG_NORMAL.equals(order.getDelFlag())) {
            throw new ServiceException("救援订单不存在");
        }
        return order;
    }

    /**
     * A technician's row is the serialization point for rescue assignment. A plain "not exists"
     * condition on two candidate orders is insufficient: concurrent transactions could both observe
     * no active order and then assign different orders to the same technician.
     */
    private void requireNoActiveRescueOrder(Long technicianId) {
        if (technicianId == null || distServiceTechnicianMapper.lockTechnicianForRescue(technicianId) == null) {
            throw new ServiceException("技师不存在或已停用，无法承接救援订单");
        }
        long activeOrderCount = count(new LambdaQueryWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getTechnicianId, technicianId)
            .eq(DistRescueOrder::getDelFlag, DEL_FLAG_NORMAL)
            .notIn(DistRescueOrder::getOrderStatus,
                RescueOrderStatus.COMPLETED.getCode(), RescueOrderStatus.CANCELLED.getCode()));
        if (activeOrderCount > 0) {
            throw new ServiceException("当前技师存在处理中救援订单，暂不能承接新的救援订单");
        }
    }

    /**
     * Position data belongs to the previous service context once a technician starts a new rescue.
     * Clearing it in the same transaction forces the owner view to wait for a fresh report instead
     * of briefly disclosing a valid-but-unrelated last position.
     */
    private void clearPreviousLocation(Long technicianId) {
        if (distServiceTechnicianMapper.update(null, new LambdaUpdateWrapper<DistServiceTechnician>()
            .eq(DistServiceTechnician::getId, technicianId)
            .eq(DistServiceTechnician::getDelFlag, DEL_FLAG_NORMAL)
            .set(DistServiceTechnician::getCurrentLongitude, null)
            .set(DistServiceTechnician::getCurrentLatitude, null)
            .set(DistServiceTechnician::getLocationUpdateTime, null)) != 1) {
            throw new ServiceException("清理技师上一订单的位置失败");
        }
    }

    /** 使用全局唯一的 Snowflake ID，避免“查询最大序号再加一”的并发碰撞。 */
    private String generateOrderNo() {
        return "RO" + IdWorker.getIdStr();
    }

    /** Rejects incomplete catalog configuration before an order can be created. */
    private String normalizeRequiredSkills(String configuredCodes) {
        if (StringUtils.isBlank(configuredCodes)) {
            throw new ServiceException("救援服务未配置必需技能，暂不能创建救援订单");
        }
        java.util.LinkedHashSet<String> codes = new java.util.LinkedHashSet<>();
        for (String rawCode : configuredCodes.split(",")) {
            ServiceTechnicianSkill skill = ServiceTechnicianSkill.fromCode(rawCode);
            if (skill == null) {
                throw new ServiceException("救援服务配置了无效的必需技能");
            }
            codes.add(skill.name());
        }
        if (codes.isEmpty()) {
            throw new ServiceException("救援服务未配置必需技能，暂不能创建救援订单");
        }
        return String.join(",", codes);
    }
}
