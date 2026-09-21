package com.ruoyi.server.support;

import com.ruoyi.server.service.VehicleMaintenancePlanService;

import com.ruoyi.server.entity.event.VehicleMaintenanceReminderSettingChangedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 保养提醒设置变更监听器。
 *
 * <p>监听器负责连接“用户偏好保存”和“车辆计划评估”两个业务能力，使两者无需相互注入。
 * 提交前同步处理可以沿用当前事务，保证提醒设置已保存但计划补评估失败时整体回滚。
 * {@code fallbackExecution} 用于兼容没有事务上下文的直接调用和测试场景，此时仍立即执行评估。</p>
 */
@Component
@RequiredArgsConstructor
public class VehicleMaintenanceReminderSettingEventListener {

    private final VehicleMaintenancePlanService vehicleMaintenancePlanService;

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT, fallbackExecution = true)
    public void onReminderSettingChanged(VehicleMaintenanceReminderSettingChangedEvent event) {
        vehicleMaintenancePlanService.evaluateOwnerPlans(event.userId());
    }
}
