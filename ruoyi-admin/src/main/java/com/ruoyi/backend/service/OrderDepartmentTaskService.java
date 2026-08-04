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
import com.ruoyi.backend.enums.PaymentType;
import com.ruoyi.backend.mapper.CarInsurancePolicyMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.OrderDepartmentTaskMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.uuid.IdUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 将订单事件转换为幂等的部门工单。
 *
 * <p>重放同一事件是安全的，因为每个 订单/部门/任务类型/轮次 组合都是唯一的。
 * 各部门只更新属于自己的工单，不会改写购车订单的快照数据。</p>
 */
@Service
@RequiredArgsConstructor
public class OrderDepartmentTaskService extends ServiceImpl<OrderDepartmentTaskMapper, OrderDepartmentTask> {
    private final ObjectMapper objectMapper;
    private final DistOrderMapper orderMapper;
    private final CarInsurancePolicyMapper insurancePolicyMapper;
    private final IOrderService orderService;

    @Transactional(rollbackFor = Exception.class)
    public void onBusinessEvent(BusinessOutbox event) {
        String type = event.getEventType();
        if ("CONTRACT_SIGNED".equals(type)) {
            JsonNode payload = readPayload(event);
            if ("car_purchase".equals(payload.path("contractType").asText())) {
                long orderId = payload.path("bizId").asLong();
                createPurchaseTasks(orderId);
            }
            return;
        }
        if ("VEHICLE_ALLOCATED".equals(type)) {
            complete(event.getAggregateId(), "vehicle", "allocate_vehicle");
            maybeUnblockDelivery(event.getAggregateId());
            return;
        }
        if ("CAR_FINAL_PAYMENT_PAID".equals(type)) {
            complete(event.getAggregateId(), "payment", "final_payment");
            maybeUnblockDelivery(event.getAggregateId());
            return;
        }
        if ("PURCHASE_FEES_CONFIRMED".equals(type)) {
            unblock(event.getAggregateId(), "payment", "final_payment", null);
            return;
        }
        if ("LOAN_MATERIALS_SUBMITTED".equals(type)) {
            markProcessing(event.getAggregateId(), "finance", "review_loan_materials");
            return;
        }
        if ("LOAN_FINANCE_FUNDED".equals(type)) {
            complete(event.getAggregateId(), "finance", "review_loan_materials");
            complete(event.getAggregateId(), "finance_payment", "confirm_bank_funding");
            maybeUnblockDelivery(event.getAggregateId());
            return;
        }
        if ("INSURANCE_POLICY_EFFECTIVE".equals(type)) {
            CarInsurancePolicy policy = insurancePolicyMapper.selectById(event.getAggregateId());
            if (policy != null) {
                complete(policy.getOrderId(), "insurance", "issue_policy");
                maybeUnblockDelivery(policy.getOrderId());
            }
            return;
        }
        if ("LICENSE_COMPLETED".equals(type)) {
            complete(event.getAggregateId(), "license", "register_vehicle");
            maybeUnblockDelivery(event.getAggregateId());
            return;
        }
        if ("VEHICLE_DELIVERED".equals(type)) {
            complete(event.getAggregateId(), "delivery", "owner_handover");
        }
    }

    public List<OrderDepartmentTask> listOwnerOrderTasks(Long ownerUserId, Long orderId) {
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null || (!Objects.equals(order.getUserId(), ownerUserId)
            && !Objects.equals(order.getCustomerUserId(), ownerUserId))) {
            throw new ServiceException("No permission to view department progress for this order");
        }
        return list(new LambdaQueryWrapper<OrderDepartmentTask>()
            .eq(OrderDepartmentTask::getOrderId, orderId)
            .orderByAsc(OrderDepartmentTask::getId));
    }

    /**
     * 后台订单工作台使用。访问权限由订单控制器的 order:query 权限兜底，
     * 此处只返回已经物化的跨部门工单事实，不重新推演流程。
     */
    public List<OrderDepartmentTask> listAdminOrderTasks(Long orderId) {
        orderService.assertAdminOrderAccessible(orderId);
        return list(new LambdaQueryWrapper<OrderDepartmentTask>()
            .eq(OrderDepartmentTask::getOrderId, orderId)
            .orderByAsc(OrderDepartmentTask::getTaskRound)
            .orderByAsc(OrderDepartmentTask::getId));
    }

    public void complete(Long orderId, String department, String taskType) {
        update(new LambdaUpdateWrapper<OrderDepartmentTask>()
            .eq(OrderDepartmentTask::getOrderId, orderId)
            .eq(OrderDepartmentTask::getDepartmentType, department)
            .eq(OrderDepartmentTask::getTaskType, taskType)
            .ne(OrderDepartmentTask::getTaskStatus, "completed")
            .set(OrderDepartmentTask::getTaskStatus, "completed")
            .set(OrderDepartmentTask::getBlockingReason, null)
            .set(OrderDepartmentTask::getCompletedTime, LocalDateTime.now()));
    }

    public void unblock(Long orderId, String department, String taskType, String reason) {
        update(new LambdaUpdateWrapper<OrderDepartmentTask>()
            .eq(OrderDepartmentTask::getOrderId, orderId)
            .eq(OrderDepartmentTask::getDepartmentType, department)
            .eq(OrderDepartmentTask::getTaskType, taskType)
            .eq(OrderDepartmentTask::getTaskStatus, "blocked")
            .set(OrderDepartmentTask::getTaskStatus, "pending")
            .set(OrderDepartmentTask::getBlockingReason, reason));
    }

    public void markProcessing(Long orderId, String department, String taskType) {
        update(new LambdaUpdateWrapper<OrderDepartmentTask>()
            .eq(OrderDepartmentTask::getOrderId, orderId)
            .eq(OrderDepartmentTask::getDepartmentType, department)
            .eq(OrderDepartmentTask::getTaskType, taskType)
            .in(OrderDepartmentTask::getTaskStatus, "pending", "blocked")
            .set(OrderDepartmentTask::getTaskStatus, "processing")
            .set(OrderDepartmentTask::getBlockingReason, null));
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
     * 前置工单全部完成后才开放交车；状态变化仍由交车接口最终 CAS，重复事件只会重复得出 pending。
     */
    private void maybeUnblockDelivery(Long orderId) {
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            return;
        }
        List<OrderDepartmentTask> tasks = list(new LambdaQueryWrapper<OrderDepartmentTask>()
            .eq(OrderDepartmentTask::getOrderId, orderId)
            .eq(OrderDepartmentTask::getTaskRound, 1));
        java.util.Map<String, String> status = tasks.stream().collect(java.util.stream.Collectors.toMap(
            task -> task.getDepartmentType() + ":" + task.getTaskType(),
            OrderDepartmentTask::getTaskStatus, (left, right) -> right));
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
        if (count(new LambdaQueryWrapper<OrderDepartmentTask>()
            .eq(OrderDepartmentTask::getOrderId, orderId)
            .eq(OrderDepartmentTask::getDepartmentType, department)
            .eq(OrderDepartmentTask::getTaskType, taskType)
            .eq(OrderDepartmentTask::getTaskRound, 1)) > 0) return;
        OrderDepartmentTask task = new OrderDepartmentTask();
        // 历史 dist_department_task.task_no 为必填唯一字段；继续生成独立编号以兼容旧后台审计口径。
        task.setTaskNo("DT" + IdUtils.fastSimpleUUID().substring(0, 24).toUpperCase());
        task.setOrderId(orderId);
        task.setDepartmentType(department);
        task.setTaskType(taskType);
        task.setTaskRound(1);
        task.setTaskStatus(status);
        task.setPrerequisiteExpression(prerequisite);
        task.setBlockingReason(blockingReason);
        task.setDueTime(LocalDateTime.now().plusDays(3));
        task.setCreateBy("event-orchestrator");
        try {
            save(task);
        } catch (DuplicateKeyException ignored) {
            // 另一个 Outbox 消费者已经按相同的确定性键生成了该工单，忽略重复插入即可。
        }
    }

    private JsonNode readPayload(BusinessOutbox event) {
        try {
            return objectMapper.readTree(event.getPayloadJson());
        } catch (Exception exception) {
            throw new ServiceException("Invalid outbox payload for order orchestration");
        }
    }
}
