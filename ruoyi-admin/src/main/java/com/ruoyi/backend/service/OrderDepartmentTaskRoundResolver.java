package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.OrderDepartmentTask;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 统一解析订单部门任务的当前有效轮次。
 *
 * <p>补件、重提会保留旧工单并创建新轮次；订单进度、交付解锁和最终交付校验都必须
 * 读取同一份最新事实，避免页面显示已完成而后端仍用历史驳回记录拦截流程。</p>
 */
public final class OrderDepartmentTaskRoundResolver {

    private OrderDepartmentTaskRoundResolver() {
    }

    /**
     * 按“部门 + 任务类型”保留当前有效任务。历史数据未填轮次时按第 1 轮处理；
     * 同轮次数据以主键较大的记录为准，兼容早期数据没有完整唯一约束的情况。
     */
    public static Map<String, OrderDepartmentTask> latestTasksByKey(List<OrderDepartmentTask> tasks) {
        Map<String, OrderDepartmentTask> latestTasks = new LinkedHashMap<>();
        for (OrderDepartmentTask task : tasks) {
            String taskKey = task.getDepartmentType() + ":" + task.getTaskType();
            latestTasks.merge(taskKey, task, OrderDepartmentTaskRoundResolver::laterTask);
        }
        return latestTasks;
    }

    private static OrderDepartmentTask laterTask(OrderDepartmentTask left, OrderDepartmentTask right) {
        int roundComparison = Integer.compare(normalizedRound(left), normalizedRound(right));
        if (roundComparison != 0) {
            return roundComparison > 0 ? left : right;
        }
        return normalizedId(left) >= normalizedId(right) ? left : right;
    }

    private static int normalizedRound(OrderDepartmentTask task) {
        return task.getTaskRound() == null ? 1 : task.getTaskRound();
    }

    private static long normalizedId(OrderDepartmentTask task) {
        return task.getId() == null ? Long.MIN_VALUE : task.getId();
    }
}
