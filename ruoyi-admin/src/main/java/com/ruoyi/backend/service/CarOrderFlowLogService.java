package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderFlowLog;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.enums.CarOrderCurrentStep;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.mapper.CarOrderFlowLogMapper;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 维护购车订单十步主流程日志。
 *
 * <p>部门内部可以有多条明细事件，但业务员端主流程只需要每个步骤的最新状态。因此这里按
 * 订单和步骤复用最新一条记录，并拒绝把已完成/已跳过节点倒退为处理中，确保 Outbox 重放
 * 不会制造重复节点或覆盖已经成立的业务事实。</p>
 */
@Service
@RequiredArgsConstructor
public class CarOrderFlowLogService {

    private final CarOrderFlowLogMapper flowLogMapper;
    private final CarOrderInfoMapper orderInfoMapper;
    private final DistOrderMapper orderMapper;

    @Transactional(rollbackFor = Exception.class)
    public void recordStep(Long orderId, CarOrderCurrentStep step, CarOrderStatus status,
                           LocalDateTime occurredTime, Long operatorId, String operatorName,
                           String remark) {
        if (orderId == null || step == null || status == null) {
            return;
        }
        CarOrder order = lockOrder(orderId);
        // 取消订单的 Outbox 事件与合同事件属于不同聚合，后到的合同事件不能重新写活已取消订单的时间线。
        if (order == null || order.getOrderStatus() == CarOrderStatus.CANCELED) {
            return;
        }
        writeStep(orderId, step, status, occurredTime, operatorId, operatorName, remark);
    }

    /**
     * 订单取消不是某个可重试的部门步骤失败，而是订单整体终止。
     *
     * <p>只将第一个未终态节点标记为取消，保留此前已成立的业务事实；后续普通事件由 {@link #recordStep}
     * 的订单状态校验拒绝写入，避免将取消订单重新展示为办理中。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public void recordOrderCancellation(Long orderId, LocalDateTime occurredTime, String remark) {
        if (orderId == null) {
            return;
        }
        CarOrder order = lockOrder(orderId);
        if (order == null || order.getOrderStatus() != CarOrderStatus.CANCELED) {
            return;
        }
        CarOrderInfo info = lockOrderInfo(orderId);
        if (info == null) {
            return;
        }
        CarOrderCurrentStep activeStep = resolveCurrentStep(info, lockFlowLogs(orderId));
        writeStep(orderId, activeStep, CarOrderStatus.CANCELED, occurredTime,
            null, "event-orchestrator", remark);
    }

    /**
     * 在持有订单快照行锁后写入单个节点并重算 currentStep。
     *
     * <p>订单创建事件和合同事件使用不同 Outbox 聚合，可能在不同应用实例并发消费。以
     * {@code car_order_info.order_id} 为串行化锁可保证二者基于同一份已提交的日志快照计算当前节点。</p>
     */
    private void writeStep(Long orderId, CarOrderCurrentStep step, CarOrderStatus status,
                           LocalDateTime occurredTime, Long operatorId, String operatorName,
                           String remark) {
        CarOrderInfo info = lockOrderInfo(orderId);
        if (info == null) {
            return;
        }
        CarOrderFlowLog existing = lockFlowLog(orderId, step);

        if (existing != null && isTerminal(existing.getStepStatus())) {
            // 已完成或明确跳过都是终态。事件重放及迟到的处理中事件不能让节点倒退。
            synchronizeCurrentStep(info, lockFlowLogs(orderId));
            return;
        }
        if (existing != null && status == existing.getStepStatus()) {
            synchronizeCurrentStep(info, lockFlowLogs(orderId));
            return;
        }

        CarOrderFlowLog log = existing == null ? new CarOrderFlowLog() : existing;
        log.setOrderId(orderId);
        log.setStepCode(step);
        log.setStepDesc(step.getDesc());
        log.setStepStatus(status);
        // 驳回/取消虽然允许金融资料重新提交后覆盖，但本次失败事实同样必须保留其实际发生时间。
        log.setCompletedTime((isTerminal(status) || status == CarOrderStatus.CANCELED)
            ? (occurredTime == null ? LocalDateTime.now() : occurredTime) : null);
        log.setOperatorId(operatorId);
        log.setOperatorName(operatorName);
        log.setRemark(remark);
        if (existing == null) {
            log.setCreateBy(operatorName == null ? "order-flow" : operatorName);
            if (flowLogMapper.insert(log) != 1) {
                throw new ServiceException("写入购车订单流程日志失败");
            }
        } else if (flowLogMapper.updateById(log) != 1) {
            throw new ServiceException("更新购车订单流程日志失败");
        }
        synchronizeCurrentStep(info, lockFlowLogs(orderId));
    }

    /**
     * currentStep 始终指向按枚举顺序找到的第一个未完成节点。
     *
     * <p>旧订单在引入全流程日志前可能只有上牌记录，此时 currentStep 之前缺少的日志视为历史已完成事实，
     * 防止新事件把旧订单从上牌节点错误退回在线下单。currentStep 之后的缺口仍保持待处理。</p>
     */
    private void synchronizeCurrentStep(CarOrderInfo info, List<CarOrderFlowLog> logs) {
        CarOrderCurrentStep storedStep = info.getCurrentStep();
        CarOrderCurrentStep previous = storedStep == null
            ? CarOrderCurrentStep.ONLINE_ORDER : storedStep;
        Map<CarOrderCurrentStep, CarOrderStatus> latestStatuses = new EnumMap<>(CarOrderCurrentStep.class);
        for (CarOrderFlowLog log : logs) {
            if (log.getStepCode() != null && log.getStepStatus() != null) {
                latestStatuses.put(log.getStepCode(), log.getStepStatus());
            }
        }

        CarOrderCurrentStep next = resolveCurrentStep(previous, latestStatuses);
        if (next != storedStep) {
            LambdaUpdateWrapper<CarOrderInfo> update = new LambdaUpdateWrapper<CarOrderInfo>()
                .eq(CarOrderInfo::getOrderId, info.getOrderId())
                .set(CarOrderInfo::getCurrentStep, next);
            if (storedStep == null) {
                update.isNull(CarOrderInfo::getCurrentStep);
            } else {
                update.eq(CarOrderInfo::getCurrentStep, storedStep);
            }
            if (orderInfoMapper.update(null, update) != 1) {
                throw new ServiceException("同步购车订单当前流程节点失败");
            }
            info.setCurrentStep(next);
        }
    }

    private CarOrderCurrentStep resolveCurrentStep(CarOrderInfo info, List<CarOrderFlowLog> logs) {
        CarOrderCurrentStep previous = info.getCurrentStep() == null
            ? CarOrderCurrentStep.ONLINE_ORDER : info.getCurrentStep();
        Map<CarOrderCurrentStep, CarOrderStatus> latestStatuses = new EnumMap<>(CarOrderCurrentStep.class);
        for (CarOrderFlowLog log : logs) {
            if (log.getStepCode() != null && log.getStepStatus() != null) {
                latestStatuses.put(log.getStepCode(), log.getStepStatus());
            }
        }
        return resolveCurrentStep(previous, latestStatuses);
    }

    private CarOrderCurrentStep resolveCurrentStep(CarOrderCurrentStep previous,
                                                    Map<CarOrderCurrentStep, CarOrderStatus> latestStatuses) {
        for (CarOrderCurrentStep candidate : CarOrderCurrentStep.values()) {
            CarOrderStatus status = latestStatuses.get(candidate);
            boolean legacyCompleted = candidate.getCode() < previous.getCode() && status == null;
            // 金融驳回和订单取消都要停留在当前节点展示原因；金融资料重新提交后可覆盖为 processing。
            if (status == CarOrderStatus.CANCELED || (!legacyCompleted && !isTerminal(status))) {
                return candidate;
            }
        }
        return CarOrderCurrentStep.CAR_DELIVERED;
    }

    private CarOrder lockOrder(Long orderId) {
        return orderMapper.selectOne(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getId, orderId)
            .last("FOR UPDATE"), false);
    }

    private CarOrderInfo lockOrderInfo(Long orderId) {
        return orderInfoMapper.selectOne(new LambdaQueryWrapper<CarOrderInfo>()
            .eq(CarOrderInfo::getOrderId, orderId)
            .last("FOR UPDATE"), false);
    }

    private CarOrderFlowLog lockFlowLog(Long orderId, CarOrderCurrentStep step) {
        return flowLogMapper.selectOne(new LambdaQueryWrapper<CarOrderFlowLog>()
            .eq(CarOrderFlowLog::getOrderId, orderId)
            .eq(CarOrderFlowLog::getStepCode, step)
            .last("FOR UPDATE"), false);
    }

    private List<CarOrderFlowLog> lockFlowLogs(Long orderId) {
        return flowLogMapper.selectList(new LambdaQueryWrapper<CarOrderFlowLog>()
            .eq(CarOrderFlowLog::getOrderId, orderId)
            .orderByAsc(CarOrderFlowLog::getId)
            .last("FOR UPDATE"));
    }

    private boolean isTerminal(CarOrderStatus status) {
        return status == CarOrderStatus.COMPLETED || status == CarOrderStatus.SKIPPED;
    }
}
