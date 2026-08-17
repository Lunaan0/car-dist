package com.ruoyi.backend.service;


import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.BusinessOutbox;
import com.ruoyi.backend.entity.domain.CarInsurancePolicy;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.OrderDepartmentTask;
import com.ruoyi.backend.enums.CarOrderCurrentStep;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.PaymentType;
import com.ruoyi.backend.mapper.CarInsurancePolicyMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.OrderDepartmentTaskMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.uuid.IdUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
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
@RequiredArgsConstructor
public class OrderDepartmentTaskService extends ServiceImpl<OrderDepartmentTaskMapper, OrderDepartmentTask>  {
    private static final String ORDER_TASK_SCENE = "order_department_task";

    private final ObjectMapper objectMapper;
    private final DistOrderMapper orderMapper;
    private final CarInsurancePolicyMapper insurancePolicyMapper;
    private final IOrderService orderService;
    private final CarOrderFlowLogService orderFlowLogService;
    private final SysBusinessNoticeBridgeService businessNoticeBridgeService;

    @Transactional(rollbackFor = Exception.class)
    public void onBusinessEvent(BusinessOutbox event) {
        String type = event.getEventType();
        if ("CAR_ORDER_CREATED".equals(type)) {
            recordFlow(event, event.getAggregateId(), CarOrderCurrentStep.ONLINE_ORDER,
                CarOrderStatus.COMPLETED, "客户已提交购车订单", event.getCreateTime());
            createDepositConfirmationTask(event.getAggregateId());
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
                recordFlow(event, orderId, CarOrderCurrentStep.DATA_AUDIT,
                    CarOrderStatus.COMPLETED, "购车资料及综合合同已确认", payloadTime(payload, "signedAt", event.getCreateTime()));
                CarOrder order = orderMapper.selectById(orderId);
                if (order != null && PaymentType.FULL.equals(order.getPaymentType())) {
                    // 全款订单没有金融建档和银行放款环节，明确标记跳过，时间线才能继续推进到保险节点。
                    recordFlow(event, orderId, CarOrderCurrentStep.FINANCE_HANDLE,
                        CarOrderStatus.SKIPPED, "全款订单无需办理金融方案", event.getCreateTime());
                    recordFlow(event, orderId, CarOrderCurrentStep.LOAN_APPROVAL,
                        CarOrderStatus.SKIPPED, "全款订单无需等待银行放款", event.getCreateTime());
                }
            }
            return;
        }
        if ("VEHICLE_ALLOCATED".equals(type)) {
            complete(event.getAggregateId(), "vehicle", "allocate_vehicle");
            recordFlow(event, event.getAggregateId(), CarOrderCurrentStep.CAR_PREP,
                CarOrderStatus.COMPLETED, "实车已分配并完成交付整备", event.getCreateTime());
            maybeUnblockDelivery(event.getAggregateId());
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
        orderService.assertAdminOrderAccessible(orderId);
        return listCurrentOrderTasks(orderId);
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

    public void markProcessing(Long orderId, String department, String taskType) {
        OrderDepartmentTask latestTask = findLatestTask(orderId, department, taskType);
        int taskRound = latestTask == null || latestTask.getTaskRound() == null ? 1 : latestTask.getTaskRound();
        markProcessing(orderId, department, taskType, taskRound);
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
        create(orderId, "payment", "final_payment", "blocked",
            PaymentType.LOAN.equals(order.getPaymentType())
                ? "finance_funded && actual_fees_confirmed" : "actual_fees_confirmed",
            "等待最终落地费用确认");
        // 配车必须由有订单权限的后台经办人手动完成，定时 Outbox 消费者只负责生成该待办。
        create(orderId, "vehicle", "allocate_vehicle", "pending",
            "deposit_paid && contract_signed", null);
        create(orderId, "delivery", "owner_handover", "blocked",
            PaymentType.LOAN.equals(order.getPaymentType())
                ? "finance_funded && final_payment_paid && insurance_effective && license_completed && vehicle_allocated"
                : "final_payment_paid && insurance_effective && license_completed && vehicle_allocated",
            "等待贷款或尾款、保险、牌证和配车流程完成");
    }

    /**
     * 新车订单创建后，财务须先按订单确认定金。若订单人员在 Outbox 消费前已经完成确认，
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
     * 前置工单全部完成后才开放交车；状态变化仍由交车接口最终 CAS，重复事件只会重复得出 pending。
     */
    private void maybeUnblockDelivery(Long orderId) {
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            return;
        }
        Map<String, String> status = listCurrentOrderTasks(orderId).stream().collect(
            java.util.stream.Collectors.toMap(
                task -> task.getDepartmentType() + ":" + task.getTaskType(),
                OrderDepartmentTask::getTaskStatus));
        List<String> required = new java.util.ArrayList<>(List.of(
            "payment:final_payment", "insurance:issue_policy",
            "license:register_vehicle", "vehicle:allocate_vehicle"));
        if (PaymentType.LOAN.equals(order.getPaymentType())) {
            required.add("finance:review_loan_materials");
            required.add("finance_payment:confirm_bank_funding");
        }
        if (required.stream().allMatch(key -> "completed".equals(status.get(key)))) {
            unblock(orderId, "delivery", "owner_handover", null);
        }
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
        TaskNotice notice = resolveTaskNotice(department, taskType);
        if (notice == null) {
            return;
        }
        CarOrder order = orderMapper.selectById(orderId);
        String orderNo = order == null || StringUtils.isEmpty(order.getOrderNo())
            ? String.valueOf(orderId) : order.getOrderNo();
        String outId = String.format("order-task:%d:%s:%s:%d:actionable",
            orderId, department, taskType, taskRound);
        String content = String.format("订单号：%s。%s", orderNo, notice.content());
        if ("payment".equals(department) && "confirm_deposit_amount".equals(taskType)) {
            // 定金确认会直接决定车主能否继续付款，管理员与财务岗位都需要可办理待办。
            businessNoticeBridgeService.publishToDepartments(ORDER_TASK_SCENE, outId,
                List.of(notice.departmentName()), notice.title(), content, true);
            return;
        }
        businessNoticeBridgeService.publishToDepartments(ORDER_TASK_SCENE, outId,
            List.of(notice.departmentName()), notice.title(), content);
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
