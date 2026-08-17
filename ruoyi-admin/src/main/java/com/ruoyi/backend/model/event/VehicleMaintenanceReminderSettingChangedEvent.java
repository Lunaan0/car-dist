package com.ruoyi.backend.model.event;

/**
 * 车主保养提醒设置变更事件。
 *
 * <p>事件只携带保养计划重新评估所需的车主标识，避免提醒设置服务直接依赖保养计划服务。
 * 具体评估规则仍由保养计划服务统一负责，事件本身不承载业务判断。</p>
 */
public record VehicleMaintenanceReminderSettingChangedEvent(Long userId) {
}
