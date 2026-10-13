package com.ruoyi.server.service.impl;

import com.ruoyi.server.service.IDistDepartmentTaskService;
import com.ruoyi.server.service.*;


import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.domain.BusinessOutbox;
import com.ruoyi.server.entity.domain.CarInsurancePolicy;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.domain.CarOrderLicense;
import com.ruoyi.server.entity.domain.OrderDepartmentTask;
import com.ruoyi.server.service.IBusinessOutboxService;
import com.ruoyi.server.enums.CarOrderCurrentStep;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.PaymentType;
import com.ruoyi.server.mapper.CarInsurancePolicyMapper;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.mapper.CarOrderLicenseMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.mapper.OrderDepartmentTaskMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.uuid.IdUtils;
import com.ruoyi.server.utils.OrderDepartmentTaskRoundResolver;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 将订单事件转换为幂等的部门工单。
 *
 * <p>重放同一事件是安全的，因为每个 订单/部门/任务类型/轮次 组合都是唯一的。
 * 各部门只更新属于自己的工单，不会改写购车订单的快照数据。</p>
 */
@Service
public class DistDepartmentTaskServiceImpl extends ServiceImpl<OrderDepartmentTaskMapper, OrderDepartmentTask> implements IDistDepartmentTaskService  {
    private static final String ORDER_TASK_SCENE = "order_department_task";
    private static final String LICENSE_WAITING_FOR_HANDOVER = "临牌已放行，等待门店完成交车并由客户确认";

    private final ObjectMapper objectMapper;
    private final DistOrderMapper orderMapper;
    private final CarOrderLicenseMapper orderLicenseMapper;
    private final CarInsurancePolicyMapper insurancePolicyMapper;
    private final IOrderService orderService;
    private final CarOrderFlowLogService orderFlowLogService;
    private final SysBusinessNoticeBridgeService businessNoticeBridgeService;

    @Autowired(required = false)
    private CarOrderInfoMapper orderInfoMapper;

    @Autowired(required = false)
    private VehicleReservationService vehicleReservationService;

    /**
     * 订单服务会通过推广收益链路间接依赖本服务。仅延迟订单服务这一项，
     * 使 Spring 可以先完成任务编排 Bean 的创建，同时保留其它依赖的启动期校验。
     */
    @Autowired
    public DistDepartmentTaskServiceImpl(ObjectMapper objectMapper,
                                      DistOrderMapper orderMapper,
                                      CarOrderLicenseMapper orderLicenseMapper,
                                      CarInsurancePolicyMapper insurancePolicyMapper,
                                      @Lazy IOrderService orderService,
                                      CarOrderFlowLogService orderFlowLogService,
                                      SysBusinessNoticeBridgeService businessNoticeBridgeService) {
        this.objectMapper = objectMapper;
        this.orderMapper = orderMapper;
        this.orderLicenseMapper = orderLicenseMapper;
        this.insurancePolicyMapper = insurancePolicyMapper;
        this.orderService = orderService;
        this.orderFlowLogService = orderFlowLogService;
        this.businessNoticeBridgeService = businessNoticeBridgeService;
    }

    /** 任务状态与通知事件必须在同一事务写入；测试或离线工具未装配时不发送旁路通知。 */
    @Autowired(required = false)
    private IBusinessOutboxService outboxService;

    @Transactional(rollbackFor = Exception.class)
    public void onBusinessEvent(BusinessOutbox event) {
        String type = event.getEventType();
        if ("CAR_ORDER_CREATED".equals(type)) {
            recordFlow(event, event.getAggregateId(), CarOrderCurrentStep.ONLINE_ORDER,
                CarOrderStatus.COMPLETED, "客户已提交购车订单", event.getCreateTime());
            CarOrder order = orderMapper.selectById(event.getAggregateId());
            if (order != null && !PaymentType.FREE_CAR.equals(order.getPaymentType())) {
                createDepositConfirmationTask(event.getAggregateId());
            }
            return;
        }
        if ("CAR_ORDER_CANCELLED".equals(type)) {
            JsonNode payload = readPayload(event);
            String reason = payload.path("reason").asText("购车订单已取消");
            cancelOutstandingTasks(event.getAggregateId(), reason);
            orderFlowLogService.recordOrderCancellation(event.getAggregateId(), event.getCreateTime(),
                reason);
            return;
        }
        if ("CONTRACT_SIGNED".equals(type)) {
            JsonNode payload = readPayload(event);
            if ("car_purchase".equals(payload.path("contractType").asText())) {
                long orderId = payload.path("bizId").asLong();
                createPurchaseTasks(orderId);
                completeVehicleAllocationAfterContractSign(orderId);
                recordFlow(event, orderId, CarOrderCurrentStep.DATA_AUDIT,
                    CarOrderStatus.COMPLETED, "购车资料及综合合同已确认", payloadTime(payload, "signedAt", event.getCreateTime()));
                CarOrder order = orderMapper.selectById(orderId);
                if (order != null && (PaymentType.FULL.equals(order.getPaymentType())
                    || PaymentType.FREE_CAR.equals(order.getPaymentType()))) {
                    // 全款和免费车都没有贷款环节，明确标记跳过后继续推进保险与牌证。
                    recordFlow(event, orderId, CarOrderCurrentStep.FINANCE_HANDLE,
                        CarOrderStatus.SKIPPED, "全款订单无需办理金融方案", event.getCreateTime());
                    recordFlow(event, orderId, CarOrderCurrentStep.LOAN_APPROVAL,
                        CarOrderStatus.SKIPPED, "全款订单无需等待银行放款", event.getCreateTime());
                }
            }
            return;
        }
        if ("VEHICLE_ALLOCATED".equals(type)) {
            JsonNode payload = readPayload(event);
            Long vehicleId = payload.hasNonNull("vehicleId")
                ? payload.path("vehicleId").asLong() : null;
            if (vehicleId == null && orderInfoMapper != null) {
                CarOrderInfo info = orderInfoMapper.selectById(event.getAggregateId());
                vehicleId = info == null ? null : info.getVehicleId();
            }
            if (vehicleId != null) {
                markVehicleAllocated(event.getAggregateId(), vehicleId);
            }
            return;
        }
        if ("CAR_FINAL_PAYMENT_PAID".equals(type)) {
            complete(event.getAggregateId(), "payment", "final_payment");
            JsonNode payload = readPayload(event);
            recordFlow(event, event.getAggregateId(), CarOrderCurrentStep.FINAL_PAYMENT,
                CarOrderStatus.COMPLETED, "尾款或首付差额已支付", payloadTime(payload, "paidTime", event.getCreateTime()));
            maybeUnblockDelivery(event.getAggregateId());
            return;
        }
        if ("PURCHASE_FEES_CONFIRMED".equals(type)) {
            unblock(event.getAggregateId(), "payment", "final_payment", null);
            return;
        }
        if ("PURCHASE_FEE_STATUS_CHANGED".equals(type)) {
            JsonNode payload = readPayload(event);
            syncFinalFeeTask(event.getAggregateId(), payload.path("feeStatus").asText(),
                payload.path("missingItems"));
            return;
        }
        if ("LOAN_MATERIALS_SUBMITTED".equals(type)) {
            startFinanceReviewRound(event.getAggregateId());
            recordFlow(event, event.getAggregateId(), CarOrderCurrentStep.FINANCE_HANDLE,
                CarOrderStatus.PROCESSING, "贷款资料已提交金融部门审核", event.getCreateTime());
            return;
        }
        if ("LOAN_FINANCE_APPROVED".equals(type)) {
            JsonNode payload = readPayload(event);
            complete(event.getAggregateId(), "finance", "review_loan_materials");
            unblock(event.getAggregateId(), "finance_payment", "confirm_bank_funding", null);
            recordFlow(event, event.getAggregateId(), CarOrderCurrentStep.FINANCE_HANDLE,
                CarOrderStatus.COMPLETED, "金融方案已审批通过", payloadTime(payload, "approvedTime", event.getCreateTime()));
            recordFlow(event, event.getAggregateId(), CarOrderCurrentStep.LOAN_APPROVAL,
                CarOrderStatus.PROCESSING, "等待银行完成放款", event.getCreateTime());
            return;
        }
        if ("LOAN_FINANCE_REJECTED".equals(type)) {
            JsonNode payload = readPayload(event);
            String reason = payload.path("reason").asText("").trim();
            rejectFinanceReview(event.getAggregateId(), reason);
            recordFlow(event, event.getAggregateId(), CarOrderCurrentStep.FINANCE_HANDLE,
                CarOrderStatus.CANCELED, reason.isEmpty() ? "金融方案审批未通过" : "金融方案审批未通过：" + reason,
                payloadTime(payload, "rejectedTime", event.getCreateTime()));
            return;
        }
        if ("LOAN_FINANCE_FUNDED".equals(type)) {
            complete(event.getAggregateId(), "finance", "review_loan_materials");
            complete(event.getAggregateId(), "finance_payment", "confirm_bank_funding");
            JsonNode payload = readPayload(event);
            // 兼容审批事件尚未被消费的情况：放款成立时，金融办理本身必然已经完成。
            recordFlow(event, event.getAggregateId(), CarOrderCurrentStep.FINANCE_HANDLE,
                CarOrderStatus.COMPLETED, "金融方案已审批通过", event.getCreateTime());
            recordFlow(event, event.getAggregateId(), CarOrderCurrentStep.LOAN_APPROVAL,
                CarOrderStatus.COMPLETED, "银行贷款已放款", payloadTime(payload, "fundedTime", event.getCreateTime()));
            maybeUnblockDelivery(event.getAggregateId());
            return;
        }
        if ("INSURANCE_POLICY_EFFECTIVE".equals(type)) {
            CarInsurancePolicy policy = insurancePolicyMapper.selectById(event.getAggregateId());
            if (policy != null) {
                complete(policy.getOrderId(), "insurance", "issue_policy");
                recordFlow(event, policy.getOrderId(), CarOrderCurrentStep.INSURANCE_ENTRY,
                    CarOrderStatus.COMPLETED, "车辆保单已录入并生效", event.getCreateTime());
                maybeUnblockDelivery(policy.getOrderId());
            }
            return;
        }
        if ("LICENSE_PROCESSING".equals(type)) {
            recordFlow(event, event.getAggregateId(), CarOrderCurrentStep.LICENSE_AUDIT,
                CarOrderStatus.PROCESSING, "上牌工单已创建，等待资料审核", event.getCreateTime());
            return;
        }
        if ("TEMP_PLATE_RELEASED_FOR_DELIVERY".equals(type)) {
            waitLicenseForOwnerConfirmation(event.getAggregateId(), LICENSE_WAITING_FOR_HANDOVER);
            maybeUnblockDelivery(event.getAggregateId());
            return;
        }
        if ("LICENSE_COMPLETED".equals(type)) {
            complete(event.getAggregateId(), "license", "register_vehicle");
            JsonNode payload = readPayload(event);
            recordFlow(event, event.getAggregateId(), CarOrderCurrentStep.LICENSE_AUDIT,
                CarOrderStatus.COMPLETED, "上牌办理完成", payloadTime(payload, "completedTime", event.getCreateTime()));
            maybeUnblockDelivery(event.getAggregateId());
            return;
        }
        if ("VEHICLE_DELIVERED".equals(type)) {
            complete(event.getAggregateId(), "delivery", "owner_handover");
            openLicenseAfterOwnerConfirmation(event.getAggregateId());
            JsonNode payload = readPayload(event);
            LocalDateTime deliveredTime = payloadTime(payload, "deliveredTime", event.getCreateTime());
            // 当前系统没有独立验车确认接口；确认交付是验车通过后的最终闸门，因此同一事实完成验车和提车归档。
            recordFlow(event, event.getAggregateId(), CarOrderCurrentStep.CAR_INSPECTION,
                CarOrderStatus.COMPLETED, "车辆已到店验收", deliveredTime);
            recordFlow(event, event.getAggregateId(), CarOrderCurrentStep.CAR_DELIVERED,
                CarOrderStatus.COMPLETED, "车辆已交付并归档", deliveredTime);
        }
    }

    private void recordFlow(BusinessOutbox event, Long orderId, CarOrderCurrentStep step,
                            CarOrderStatus status, String remark, LocalDateTime occurredTime) {
        orderFlowLogService.recordStep(orderId, step, status, occurredTime,
            null, "event-orchestrator", remark);
    }

    /** 外部事件时间格式异常时回退到 Outbox 创建时间，避免流程编排因展示时间解析失败而整体重试。 */
    private LocalDateTime payloadTime(JsonNode payload, String fieldName, LocalDateTime fallback) {
        String value = payload.path(fieldName).asText(null);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return LocalDateTime.parse(value);
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    public List<OrderDepartmentTask> listOwnerOrderTasks(Long ownerUserId, Long orderId) {
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null || (!Objects.equals(order.getUserId(), ownerUserId)
            && !Objects.equals(order.getCustomerUserId(), ownerUserId))) {
            throw new ServiceException("No permission to view department progress for this order");
        }
        return listCurrentOrderTasks(orderId);
    }

    /**
     * 后台订单工作台使用。访问权限由订单控制器的 order:query 权限兜底，
     * 此处只返回已经物化的跨部门工单事实，不重新推演流程。
     */
    public List<OrderDepartmentTask> listAdminOrderTasks(Long orderId) {
        if (orderMapper.selectById(orderId) == null) {
            throw new ServiceException("订单不存在");
        }
        reopenFinalPaymentTaskForConfirmedContractQuote(orderId);
        return listCurrentOrderTasks(orderId);
    }

    /**
     * 兼容旧版本已经生成的“等待实际费用登记”待办：签约报价确认并满足贷款审批后，
     * 仅将仍处于 blocked 的尾款任务解锁一次，避免历史工单继续显示已废弃的费用登记门槛。
     */
    private void reopenFinalPaymentTaskForConfirmedContractQuote(Long orderId) {
        CarOrder order = orderMapper.selectById(orderId);
        CarOrderInfo info = orderInfoMapper == null ? null : orderInfoMapper.selectById(orderId);
        if (order == null || info == null || order.getContractSignedTime() == null
            || order.getFinalPaymentPaidTime() != null || order.getDeliveredTime() != null
            || !PurchaseFeeFinalizationService.hasConfirmedContractQuote(info)) {
            return;
        }
        boolean financeReady = !PaymentType.LOAN.equals(order.getPaymentType())
            || (info.getRepaymentStatus() != null
                && List.of("approved", "funding_in_progress", "funded", "repaying", "settled")
                    .contains(info.getRepaymentStatus()));
        OrderDepartmentTask task = findLatestTask(orderId, "payment", "final_payment");
        if (financeReady && task != null && "blocked".equals(task.getTaskStatus())) {
            unblock(orderId, "payment", "final_payment",
                "签约时确认的五项费用已锁定，等待车主支付尾款或首付差额");
        }
    }

    /**
     * 同一部门任务在补件、重提后会产生多个轮次。订单当前进度只应暴露最新轮次，
     * 旧轮次继续保留在工单表中供审计使用，不能覆盖当前已通过或处理中状态。
     */
    private List<OrderDepartmentTask> listCurrentOrderTasks(Long orderId) {
        List<OrderDepartmentTask> tasks = list(new LambdaQueryWrapper<OrderDepartmentTask>()
            .eq(OrderDepartmentTask::getOrderId, orderId));
        return List.copyOf(OrderDepartmentTaskRoundResolver.latestTasksByKey(tasks).values());
    }

    public void complete(Long orderId, String department, String taskType) {
        update(new LambdaUpdateWrapper<OrderDepartmentTask>()
            .eq(OrderDepartmentTask::getOrderId, orderId)
            .eq(OrderDepartmentTask::getDepartmentType, department)
            .eq(OrderDepartmentTask::getTaskType, taskType)
            .in(OrderDepartmentTask::getTaskStatus, "pending", "processing", "blocked")
            .set(OrderDepartmentTask::getTaskStatus, "completed")
            .set(OrderDepartmentTask::getBlockingReason, null)
            .set(OrderDepartmentTask::getCompletedTime, LocalDateTime.now()));
        // 部门工单状态与后台收件箱处理状态必须同步；只更新工单表会让铃铛中的待办永久催办。
        businessNoticeBridgeService.processBusinessEventsByOutIdPrefix(0L, ORDER_TASK_SCENE,
            String.format("order-task:%d:%s:%s:", orderId, department, taskType),
            "completed", "订单部门任务已完成");
    }

    /**
     * 在实车已经由当前订单预占并锁定后，同步完成配车任务并重算待交车阶段。
     * 此操作在调用方业务事务中执行；Outbox 事件仍用于通知和异步审计，但幂等事件已存在时，
     * 任务完成与阶段推进也不会因此停留在旧状态。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markVehicleAllocated(Long orderId, Long vehicleId) {
        if (orderId == null || vehicleId == null) {
            throw new ServiceException("订单编号和实车编号不能为空");
        }
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null) throw new ServiceException("购车订单不存在");
        if (CarOrderStatus.CANCELED.equals(order.getOrderStatus()) || order.getDeliveredTime() != null) {
            throw new ServiceException("已取消或已交付订单不能完成车辆分配");
        }
        if (order.getContractSignedTime() == null) {
            throw new ServiceException("购车合同签署后才能完成车辆分配");
        }
        if (vehicleReservationService == null || orderInfoMapper == null) {
            throw new ServiceException("车辆库存校验服务暂不可用，请稍后重试");
        }

        CarOrderInfo info = orderInfoMapper.selectById(orderId);
        if (info == null || !Objects.equals(info.getVehicleId(), vehicleId)) {
            throw new ServiceException("订单绑定实车已变化，请刷新后重试");
        }
        // reserveForOrder 会校验车型、颜色、门店及库存占用归属，避免只凭快照 ID 完成任务。
        vehicleReservationService.reserveForOrder(orderId, PaymentType.FREE_CAR.equals(order.getPaymentType()));
        String vehicleStatus = vehicleReservationService.getOrderVehicleStatus(orderId);
        if ("reserved".equals(vehicleStatus)) {
            vehicleReservationService.promoteReservedToLocked(orderId, LocalDateTime.now());
            vehicleStatus = "locked";
        }
        if (!"locked".equals(vehicleStatus)) {
            throw new ServiceException("实车未处于当前订单有效锁定状态，不能完成车辆分配");
        }

        OrderDepartmentTask task = findLatestTask(orderId, "vehicle", "allocate_vehicle");
        if (task == null) {
            createPurchaseTasks(orderId);
            task = findLatestTask(orderId, "vehicle", "allocate_vehicle");
        }
        if (task == null) {
            throw new ServiceException("车辆分配任务不存在，暂不能推进交车阶段");
        }
        boolean changed = update(new LambdaUpdateWrapper<OrderDepartmentTask>()
            .eq(OrderDepartmentTask::getOrderId, orderId)
            .eq(OrderDepartmentTask::getDepartmentType, "vehicle")
            .eq(OrderDepartmentTask::getTaskType, "allocate_vehicle")
            .eq(task.getTaskRound() != null, OrderDepartmentTask::getTaskRound, task.getTaskRound())
            .in(OrderDepartmentTask::getTaskStatus, "pending", "processing", "blocked")
            .set(OrderDepartmentTask::getTaskStatus, "completed")
            .set(OrderDepartmentTask::getBlockingReason, null)
            .set(OrderDepartmentTask::getCompletedTime, LocalDateTime.now()));
        if (changed) {
            businessNoticeBridgeService.processBusinessEventsByOutIdPrefix(0L, ORDER_TASK_SCENE,
                String.format("order-task:%d:vehicle:allocate_vehicle:", orderId),
                "completed", "订单部门任务已完成");
            orderFlowLogService.recordStep(orderId, CarOrderCurrentStep.CAR_PREP,
                CarOrderStatus.COMPLETED, LocalDateTime.now(), null, "vehicle-allocation",
                "实车已分配并锁定，车辆调度任务已完成");
        }
        // 即使任务此前已完成，也重算一次订单阶段，修复任务事实与 purchaseStage 不一致的历史订单。
        maybeUnblockDelivery(orderId);
    }

    public void unblock(Long orderId, String department, String taskType, String reason) {
        boolean changed = update(new LambdaUpdateWrapper<OrderDepartmentTask>()
            .eq(OrderDepartmentTask::getOrderId, orderId)
            .eq(OrderDepartmentTask::getDepartmentType, department)
            .eq(OrderDepartmentTask::getTaskType, taskType)
            .eq(OrderDepartmentTask::getTaskStatus, "blocked")
            .set(OrderDepartmentTask::getTaskStatus, "pending")
            .set(OrderDepartmentTask::getBlockingReason, reason));
        if (changed || isTaskActionable(orderId, department, taskType, 1)) {
            publishActionableTaskNotice(orderId, department, taskType, 1);
        }
    }

    /** 费用收集、后台确认、车主确认和尾款支付是单向阶段，尾款任务只在车主确认费用后开放。 */
    private void syncFinalFeeTask(Long orderId, String feeStatus, JsonNode missingItems) {
        if (PurchaseFeeFinalizationService.STATUS_CONFIRMED.equals(feeStatus)) {
            unblock(orderId, "payment", "final_payment", "最终费用已确认，等待车主支付尾款或首付差额");
            return;
        }
        String reason;
        if (PurchaseFeeFinalizationService.STATUS_OWNER_CONFIRMATION_REQUIRED.equals(feeStatus)) {
            reason = "等待车主确认最终落地费用";
        } else if (PurchaseFeeFinalizationService.STATUS_BACKEND_CONFIRMATION_REQUIRED.equals(feeStatus)) {
            reason = "五项最终费用已齐，等待订单经办人复核并提交车主确认";
        } else {
            List<String> missing = new java.util.ArrayList<>();
            if (missingItems != null && missingItems.isArray()) {
                missingItems.forEach(item -> {
                    if (!item.asText().isBlank()) missing.add(item.asText());
                });
            }
            reason = missing.isEmpty() ? "等待各部门登记最终费用实额"
                : "等待登记最终费用：" + String.join("、", missing);
        }
        blockTask(orderId, "payment", "final_payment", reason);
    }

    public void markProcessing(Long orderId, String department, String taskType) {
        OrderDepartmentTask latestTask = findLatestTask(orderId, department, taskType);
        int taskRound = latestTask == null || latestTask.getTaskRound() == null ? 1 : latestTask.getTaskRound();
        markProcessing(orderId, department, taskType, taskRound);
    }

    /**
     * 门店开始填写交车资料后，交车任务进入处理中。牌照任务此时仍处于等待状态，
     * 因为正式上牌受理必须以客户确认提车和订单 deliveredTime 为准。
     */
    public void markDeliveryDraft(Long orderId) {
        markProcessing(orderId, "delivery", "owner_handover");
        waitLicenseForOwnerConfirmation(orderId, LICENSE_WAITING_FOR_HANDOVER);
    }

    /** 门店提交后，两项任务都等待客户本人操作，后台和牌照部都不能代确认。 */
    public void waitForOwnerConfirmation(Long orderId, int revisionNo) {
        String reason = "第 " + revisionNo + " 轮交车资料已提交，等待客户确认提车";
        blockTask(orderId, "delivery", "owner_handover", reason);
        waitLicenseForOwnerConfirmation(orderId, reason);
    }

    /** 客户退回只重新开放门店整改，正式上牌仍继续等待。 */
    public void reopenDeliveryAfterOwnerRejected(Long orderId, int revisionNo) {
        String reason = "客户已退回第 " + revisionNo + " 轮交车资料，等待门店整改";
        setTaskPending(orderId, "delivery", "owner_handover", reason,
            "rectification-" + revisionNo);
        waitLicenseForOwnerConfirmation(orderId, reason);
    }

    /**
     * 正式交付事实写入后等待客户上传正式双证。使用独立通知阶段键，避免首次牌证办理通知已关闭后
     * 因幂等键相同而无法再次提醒牌照部。
     */
    public void openLicenseAfterOwnerConfirmation(Long orderId) {
        setTaskPending(orderId, "license", "register_vehicle",
            "客户已确认提车，等待客户自行办理正式车牌并上传行驶证和绿本", "post-delivery-formal-docs");
    }

    private void markProcessing(Long orderId, String department, String taskType, int taskRound) {
        boolean changed = update(new LambdaUpdateWrapper<OrderDepartmentTask>()
            .eq(OrderDepartmentTask::getOrderId, orderId)
            .eq(OrderDepartmentTask::getDepartmentType, department)
            .eq(OrderDepartmentTask::getTaskType, taskType)
            .eq(OrderDepartmentTask::getTaskRound, taskRound)
            .in(OrderDepartmentTask::getTaskStatus, "pending", "blocked")
            .set(OrderDepartmentTask::getTaskStatus, "processing")
            .set(OrderDepartmentTask::getBlockingReason, null));
        // 保险、牌证和贷款资料可能从业务入口直接进入办理中，此时才是对应部门第一次具备
        // 处理条件的时刻。与 pending 共用任务级幂等键，避免先解锁后办理产生两条提醒。
        if (changed || isTaskActionable(orderId, department, taskType, taskRound)) {
            publishActionableTaskNotice(orderId, department, taskType, taskRound);
        }
    }

    /**
     * 金融方案被驳回后，原审核工单作为一轮完整事实保留；客户重新提交时创建下一轮，
     * 避免把旧轮次直接改回处理中而丢失驳回审计记录。Outbox 重放只会命中当前处理中轮次。
     */
    private void startFinanceReviewRound(Long orderId) {
        OrderDepartmentTask latestTask = findLatestTask(orderId, "finance", "review_loan_materials");
        if (latestTask == null) {
            create(orderId, "finance", "review_loan_materials", 1, "processing",
                "contract_signed && required_materials_uploaded", null);
            return;
        }
        int taskRound = latestTask.getTaskRound() == null ? 1 : latestTask.getTaskRound();
        if (List.of("rejected", "cancelled", "closed").contains(latestTask.getTaskStatus())) {
            create(orderId, "finance", "review_loan_materials", taskRound + 1, "processing",
                "contract_signed && required_materials_uploaded", null);
            return;
        }
        markProcessing(orderId, "finance", "review_loan_materials", taskRound);
    }

    private void rejectFinanceReview(Long orderId, String reason) {
        update(new LambdaUpdateWrapper<OrderDepartmentTask>()
            .eq(OrderDepartmentTask::getOrderId, orderId)
            .eq(OrderDepartmentTask::getDepartmentType, "finance")
            .eq(OrderDepartmentTask::getTaskType, "review_loan_materials")
            .in(OrderDepartmentTask::getTaskStatus, "pending", "processing")
            .set(OrderDepartmentTask::getTaskStatus, "rejected")
            .set(OrderDepartmentTask::getBlockingReason,
                StringUtils.isEmpty(reason) ? "金融方案审批未通过" : reason)
            .set(OrderDepartmentTask::getCompletedTime, LocalDateTime.now()));
        businessNoticeBridgeService.processBusinessEventsByOutIdPrefix(0L, ORDER_TASK_SCENE,
            String.format("order-task:%d:finance:review_loan_materials:", orderId),
            "closed", "金融方案审批未通过");
    }

    private void cancelOutstandingTasks(Long orderId, String reason) {
        update(new LambdaUpdateWrapper<OrderDepartmentTask>()
            .eq(OrderDepartmentTask::getOrderId, orderId)
            .in(OrderDepartmentTask::getTaskStatus, "pending", "processing", "blocked")
            .set(OrderDepartmentTask::getTaskStatus, "cancelled")
            .set(OrderDepartmentTask::getBlockingReason, reason)
            .set(OrderDepartmentTask::getCompletedTime, LocalDateTime.now()));
        businessNoticeBridgeService.processBusinessEventsByOutIdPrefix(0L, ORDER_TASK_SCENE,
            "order-task:" + orderId + ":", "closed", reason);
    }

    private OrderDepartmentTask findLatestTask(Long orderId, String department, String taskType) {
        List<OrderDepartmentTask> tasks = list(new LambdaQueryWrapper<OrderDepartmentTask>()
            .eq(OrderDepartmentTask::getOrderId, orderId)
            .eq(OrderDepartmentTask::getDepartmentType, department)
            .eq(OrderDepartmentTask::getTaskType, taskType)
            .orderByDesc(OrderDepartmentTask::getTaskRound)
            .orderByDesc(OrderDepartmentTask::getId)
            .last("LIMIT 1"));
        return tasks.isEmpty() ? null : tasks.get(0);
    }

    /**
     * 合同签署与后续部门操作可能紧邻发生。业务入口同步确保工单已创建，Outbox 重放仍由唯一键保证幂等。
     */
    @Transactional(rollbackFor = Exception.class)
    public void ensurePurchaseTasks(Long orderId) {
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new ServiceException("购车订单不存在");
        }
        if (order.getContractSignedTime() == null) {
            throw new ServiceException("购车合同生效后才能创建部门办理任务");
        }
        createPurchaseTasks(orderId);
    }

    private void createPurchaseTasks(Long orderId) {
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new ServiceException("用于部门编排的购车订单不存在");
        }
        CarOrderInfo feeInfo = orderInfoMapper == null ? null : orderInfoMapper.selectById(orderId);
        boolean feeSnapshotConfirmed = feeInfo != null
            && (PurchaseFeeFinalizationService.hasConfirmedContractQuote(feeInfo)
                || PurchaseFeeFinalizationService.STATUS_CONFIRMED.equals(feeInfo.getFeeAdjustmentStatus()));
        boolean financeReady = !PaymentType.LOAN.equals(order.getPaymentType())
            || (feeInfo != null && feeInfo.getRepaymentStatus() != null
                && List.of("approved", "funding_in_progress", "funded", "repaying", "settled")
                    .contains(feeInfo.getRepaymentStatus()));
        if (PaymentType.LOAN.equals(order.getPaymentType())) {
            create(orderId, "finance", "review_loan_materials", "pending",
                "contract_signed && required_materials_uploaded", null);
            create(orderId, "finance_payment", "confirm_bank_funding", "blocked",
                "finance_approved", "等待贷款审批通过");
        }
        create(orderId, "insurance", "issue_policy", "pending",
            "contract_signed && insurance_plan_confirmed", null);
        create(orderId, "license", "register_vehicle", "pending",
            "contract_signed && license_materials_approved", null);
        String finalPaymentStatus = feeSnapshotConfirmed && financeReady ? "pending" : "blocked";
        String finalPaymentPrerequisite = PurchaseFeeFinalizationService.hasConfirmedContractQuote(feeInfo)
            ? (PaymentType.LOAN.equals(order.getPaymentType())
                ? "finance_approved && contract_quote_confirmed" : "contract_quote_confirmed")
            : (PaymentType.LOAN.equals(order.getPaymentType())
                ? "finance_funded && actual_fees_confirmed" : "actual_fees_confirmed");
        String finalPaymentBlockingReason = feeSnapshotConfirmed
            ? (financeReady ? null : "等待贷款审批通过") : "等待最终落地费用确认";
        create(orderId, "payment", "final_payment", finalPaymentStatus,
            finalPaymentPrerequisite, finalPaymentBlockingReason);
        // 定金支付或免费车合同准备阶段通常已锁定实车；合同签署事件会据此自动完成配车任务。
        // 未绑定实车的历史订单仍保留待处理任务，由后台经办人使用订单入口补充分配。
        create(orderId, "vehicle", "allocate_vehicle", "pending",
            PaymentType.FREE_CAR.equals(order.getPaymentType())
                ? "free_car_qualification_bound && contract_signed"
                : "deposit_paid && contract_signed", null);
        create(orderId, "delivery", "owner_handover", "blocked",
            PaymentType.LOAN.equals(order.getPaymentType())
                ? "finance_funded && final_payment_paid && insurance_effective && temp_plate_released && vehicle_allocated"
                : "final_payment_paid && insurance_effective && temp_plate_released && vehicle_allocated",
            "等待贷款或尾款、保险、临牌放行和配车流程完成");
    }

    /**
     * 定金支付时订单已预占并锁定实车，免费车则在生成合同前完成预占、签署时锁定。
     * 合同生效后直接把这项库存事实同步为已完成部门任务，避免要求后台重复点击配车。
     * 仅处理订单自身确实持有的 RESERVED/LOCKED 车辆；没有绑定或库存异常时保留待处理任务，
     * 让订单详情中的人工补充分配入口继续承接历史数据和库存异常。
     */
    private void completeVehicleAllocationAfterContractSign(Long orderId) {
        if (orderInfoMapper == null || vehicleReservationService == null) {
            return;
        }
        CarOrderInfo info = orderInfoMapper.selectById(orderId);
        if (info == null || info.getVehicleId() == null) {
            return;
        }
        String vehicleStatus = vehicleReservationService.getOrderVehicleStatus(orderId);
        if (!"reserved".equals(vehicleStatus) && !"locked".equals(vehicleStatus)) {
            return;
        }
        // 合同签署 Outbox 可能晚于支付事件处理；把任务同步与订单阶段推进收敛到同一幂等入口。
        markVehicleAllocated(orderId, info.getVehicleId());
    }

    /**
     * 车辆购车订单创建后，财务须先按订单确认定金。若订单人员在 Outbox 消费前已经完成确认，
     * 仍保留一条已完成工单作为审计事实，但不再补发过期的待办通知。
     */
    private void createDepositConfirmationTask(Long orderId) {
        CarOrder order = orderMapper.selectById(orderId);
        boolean confirmed = order != null && order.getDepositAmountCents() != null
            && order.getDepositAmountCents() > 0;
        create(orderId, "payment", "confirm_deposit_amount", 1,
            confirmed ? "completed" : "pending", "order_created", null);
    }

    /**
     * 交车前任务完成且临牌已经放行后才开放门店登记交车资料。license:register_vehicle 在此时
     * 必须是等待态而不是完成态，因为正式上牌受理属于客户确认提车后的后置流程。
     */
    private void maybeUnblockDelivery(Long orderId) {
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            return;
        }
        Map<String, OrderDepartmentTask> tasks = listCurrentOrderTasks(orderId).stream().collect(
            java.util.stream.Collectors.toMap(
                task -> task.getDepartmentType() + ":" + task.getTaskType(),
                task -> task));
        OrderDepartmentTask deliveryTask = tasks.get("delivery:owner_handover");
        // 门店已经提交后，后续部门事件不得把“等待客户确认”错误恢复为可办理。
        if (deliveryTask != null && "blocked".equals(deliveryTask.getTaskStatus())
            && StringUtils.isNotEmpty(deliveryTask.getBlockingReason())
            && deliveryTask.getBlockingReason().contains("等待客户确认提车")) {
            return;
        }
        boolean tempPlateReleased = isTemporaryPlateReleased(orderId);
        List<String> required = new java.util.ArrayList<>(List.of(
            "payment:final_payment", "insurance:issue_policy",
            "vehicle:allocate_vehicle"));
        if (PaymentType.LOAN.equals(order.getPaymentType())) {
            required.add("finance:review_loan_materials");
            required.add("finance_payment:confirm_bank_funding");
        }
        if (tempPlateReleased && required.stream().allMatch(key -> {
            OrderDepartmentTask task = tasks.get(key);
            return task != null && "completed".equals(task.getTaskStatus());
        })) {
            promoteOrderToReadyForDelivery(order);
            unblock(orderId, "delivery", "owner_handover", null);
        }
    }

    /**
     * 临牌放行只是交车前置条件之一。贷款订单在实际放款时会回写为 wait_invoice，
     * 因此不能依赖配车时的旧阶段快照；只有全部交车前工单完成后，才统一推进到
     * ready_for_delivery，供门店端展示登记交车资料入口。
     */
    private void promoteOrderToReadyForDelivery(CarOrder order) {
        if ("ready_for_delivery".equals(order.getPurchaseStage())) {
            return;
        }
        int updated = orderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            .eq(CarOrder::getId, order.getId())
            .isNull(CarOrder::getDeliveredTime)
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .set(CarOrder::getPurchaseStage, "ready_for_delivery"));
        if (updated == 1) {
            order.setPurchaseStage("ready_for_delivery");
        }
    }

    /**
     * 临牌放行必须以牌证工单的审核事实为准，不能根据部门任务的阻塞文案推断。
     * 后者也可能表示资料未齐或其他前置条件未完成，若据此开放交车会重新引入流程越权。
     */
    private boolean isTemporaryPlateReleased(Long orderId) {
        CarOrderLicense license = orderLicenseMapper.selectOne(new LambdaQueryWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getOrderId, orderId)
            .last("limit 1"));
        if (license == null) {
            return false;
        }
        boolean normalRelease = "APPROVED".equals(license.getTempPlateReviewStatus())
            && "TEMP_PLATE_COMPLETED".equals(license.getLicenseStatus());
        boolean forcedRelease = "READY_FOR_DELIVERY".equals(license.getLicenseStatus())
            && StringUtils.isNotEmpty(StringUtils.trim(license.getForcedDeliveryReason()));
        return normalRelease || forcedRelease;
    }

    private void waitLicenseForOwnerConfirmation(Long orderId, String reason) {
        blockTask(orderId, "license", "register_vehicle", reason);
    }

    /** 阻塞任务时同步关闭旧的部门待办，避免牌照部在等待客户期间继续收到催办。 */
    private void blockTask(Long orderId, String department, String taskType, String reason) {
        OrderDepartmentTask task = findLatestTask(orderId, department, taskType);
        if (task == null || List.of("completed", "cancelled", "closed").contains(task.getTaskStatus())) {
            return;
        }
        update(new LambdaUpdateWrapper<OrderDepartmentTask>()
            .eq(OrderDepartmentTask::getId, task.getId())
            .in(OrderDepartmentTask::getTaskStatus, "pending", "processing", "blocked")
            .set(OrderDepartmentTask::getTaskStatus, "blocked")
            .set(OrderDepartmentTask::getBlockingReason, reason)
            .set(OrderDepartmentTask::getCompletedTime, null));
        businessNoticeBridgeService.processBusinessEventsByOutIdPrefix(0L, ORDER_TASK_SCENE,
            String.format("order-task:%d:%s:%s:", orderId, department, taskType),
            "closed", reason);
    }

    private void setTaskPending(Long orderId, String department, String taskType, String reason, String noticePhase) {
        OrderDepartmentTask task = findLatestTask(orderId, department, taskType);
        if (task == null || List.of("completed", "cancelled", "closed").contains(task.getTaskStatus())) {
            return;
        }
        update(new LambdaUpdateWrapper<OrderDepartmentTask>()
            .eq(OrderDepartmentTask::getId, task.getId())
            .in(OrderDepartmentTask::getTaskStatus, "pending", "processing", "blocked")
            .set(OrderDepartmentTask::getTaskStatus, "pending")
            .set(OrderDepartmentTask::getBlockingReason, reason)
            .set(OrderDepartmentTask::getCompletedTime, null));
        publishActionableTaskNotice(orderId, department, taskType,
            task.getTaskRound() == null ? 1 : task.getTaskRound(), noticePhase);
    }

    private void create(Long orderId, String department, String taskType, String status,
                        String prerequisite, String blockingReason) {
        create(orderId, department, taskType, 1, status, prerequisite, blockingReason);
    }

    private void create(Long orderId, String department, String taskType, int taskRound, String status,
                        String prerequisite, String blockingReason) {
        if (count(new LambdaQueryWrapper<OrderDepartmentTask>()
            .eq(OrderDepartmentTask::getOrderId, orderId)
            .eq(OrderDepartmentTask::getDepartmentType, department)
            .eq(OrderDepartmentTask::getTaskType, taskType)
            .eq(OrderDepartmentTask::getTaskRound, taskRound)) > 0) {
            // Outbox 重放时再次尝试同一个幂等通知，可补偿“任务已存在但通知尚未落库”的短暂失败。
            if (isTaskActionable(orderId, department, taskType, taskRound)) {
                publishActionableTaskNotice(orderId, department, taskType, taskRound);
            }
            return;
        }
        OrderDepartmentTask task = new OrderDepartmentTask();
        // 历史 dist_department_task.task_no 为必填唯一字段；继续生成独立编号以兼容旧后台审计口径。
        task.setTaskNo("DT" + IdUtils.fastSimpleUUID().substring(0, 24).toUpperCase());
        task.setOrderId(orderId);
        task.setDepartmentType(department);
        task.setTaskType(taskType);
        task.setTaskRound(taskRound);
        task.setTaskStatus(status);
        task.setPrerequisiteExpression(prerequisite);
        task.setBlockingReason(blockingReason);
        task.setDueTime(LocalDateTime.now().plusDays(1));
        task.setCreateBy("event-orchestrator");
        try {
            save(task);
            if (List.of("pending", "processing").contains(status)) {
                publishActionableTaskNotice(orderId, department, taskType, taskRound);
            }
        } catch (DuplicateKeyException ignored) {
            // 另一个 Outbox 消费者已经按相同的确定性键生成了该工单，忽略重复插入即可。
            if (List.of("pending", "processing").contains(status)) {
                publishActionableTaskNotice(orderId, department, taskType, taskRound);
            }
        }
    }

    /**
     * 按任务职责发送不同的办理提醒。通知键只描述“该轮任务已经可办理”这一事实，pending 与
     * processing 共用同一键；事件重放、同步兜底和异步消费同时发生时，后台仍只产生一条消息。
     */
    private void publishActionableTaskNotice(Long orderId, String department, String taskType, int taskRound) {
        publishActionableTaskNotice(orderId, department, taskType, taskRound, "actionable");
    }

    private void publishActionableTaskNotice(Long orderId, String department, String taskType, int taskRound,
                                             String noticePhase) {
        TaskNotice notice = resolveTaskNotice(department, taskType);
        if (notice == null) {
            return;
        }
        CarOrder order = orderMapper.selectById(orderId);
        String orderNo = order == null || StringUtils.isEmpty(order.getOrderNo())
            ? String.valueOf(orderId) : order.getOrderNo();
        String outId = String.format("order-task:%d:%s:%s:%d:%s",
            orderId, department, taskType, taskRound, noticePhase);
        String content = String.format("订单号：%s。%s", orderNo, notice.content());
        boolean includeSuperAdmin = "payment".equals(department) && "confirm_deposit_amount".equals(taskType);
        if (outboxService == null) {
            // 生产环境始终由 Spring 注入 Outbox；该分支只保留旧单测/离线工具的可运行性。
            // 正式运行不会走到这里，因此业务通知不会绕过 MQ；离线工具没有通知投递能力时安全跳过。
            return;
        }
        outboxService.append("order_department_task", orderId,
            DistMessageNotifyService.EVENT_BACKEND_SCENE_PUBLISH,
            "order-task-notice:" + outId,
            Map.of("sceneCode", ORDER_TASK_SCENE, "outId", outId,
                "departmentNames", List.of(notice.departmentName()), "title", notice.title(),
                "content", content, "includeSuperAdmin", includeSuperAdmin));
    }

    private boolean isTaskActionable(Long orderId, String department, String taskType, int taskRound) {
        return count(new LambdaQueryWrapper<OrderDepartmentTask>()
            .eq(OrderDepartmentTask::getOrderId, orderId)
            .eq(OrderDepartmentTask::getDepartmentType, department)
            .eq(OrderDepartmentTask::getTaskType, taskType)
            .eq(OrderDepartmentTask::getTaskRound, taskRound)
            .in(OrderDepartmentTask::getTaskStatus, "pending", "processing")) > 0;
    }

    /** 未登记的任务不发送通知，避免新增任务类型时误投到不相关部门。 */
    private TaskNotice resolveTaskNotice(String department, String taskType) {
        String taskKey = department + ":" + taskType;
        return switch (taskKey) {
            case "finance:review_loan_materials" ->
                new TaskNotice("金融部", "贷款资料待审核", "客户贷款资料已提交，请审核金融方案。");
            case "finance_payment:confirm_bank_funding" ->
                new TaskNotice("金融部", "银行放款待确认", "金融方案已审批通过，请跟进并确认银行放款。");
            case "insurance:issue_policy" ->
                new TaskNotice("保险部", "车辆保险待办理", "保险方案已确认，请完成投保、保单录入及生效确认。");
            case "license:register_vehicle" ->
                new TaskNotice("牌证部", "车辆上牌待办理", "上牌申请已提交，请审核资料并推进选号、制证和归档。");
            case "payment:final_payment" ->
                new TaskNotice("财务部", "购车尾款待确认", "最终落地费用已确认，请核对并跟进尾款或首付差额。");
            case "payment:confirm_deposit_amount" ->
                new TaskNotice("财务部", "购车定金待确认", "请进入订单详情设置定金金额。");
            case "vehicle:allocate_vehicle" ->
                new TaskNotice("车源部", "购车订单待配车", "购车合同已生效，请分配实车并完成交付整备。");
            case "delivery:owner_handover" ->
                new TaskNotice("车源部", "车辆待交付", "款项、保险、牌证及配车前置流程已完成，请安排验车和交付归档。");
            default -> null;
        };
    }

    private record TaskNotice(String departmentName, String title, String content) {
    }

    private JsonNode readPayload(BusinessOutbox event) {
        try {
            return objectMapper.readTree(event.getPayloadJson());
        } catch (Exception exception) {
            throw new ServiceException("Invalid outbox payload for order orchestration");
        }
    }
}
