package com.ruoyi.backend.entity.vo;

import lombok.Builder;
import lombok.Data;

/** App 全局提醒原始计数，由各端按既定口径组合展示。 */
@Data
@Builder
public class AppAttentionSummaryVO {
    private long notificationUnreadCount;
    private long ownerPendingAppointmentChangeCount;
    private long technicianPendingOrderConfirmationCount;
    private long technicianPendingAppointmentChangeCount;
}
