package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.vo.AppAttentionSummaryVO;
import com.ruoyi.backend.mapper.DistMaintenanceAppointmentChangeMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.backend.mapper.SalesmanNotificationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 汇总当前 App 用户的站内未读和需要本人处理的业务待办。 */
@Service
@RequiredArgsConstructor
public class AppAttentionSummaryService {
    private static final String AUDIT_APPROVED = "APPROVED";

    private final SalesmanNotificationMapper notificationMapper;
    private final DistMaintenanceAppointmentChangeMapper appointmentChangeMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistRescueOrderMapper rescueOrderMapper;
    private final IDistServiceTechnicianService technicianService;

    public AppAttentionSummaryVO getSummary(Long userId) {
        long technicianOrderCount = 0;
        long technicianAppointmentChangeCount = 0;
        DistServiceTechnician technician = technicianService.getMyProfile(userId);
        // 普通车主没有技师档案是正常情况；审核未通过的档案也不应暴露技师工作台待办。
        if (technician != null && AUDIT_APPROVED.equals(technician.getAuditStatus())) {
            technicianOrderCount = maintenanceOrderMapper.countPendingTechnicianConfirmation(technician.getId())
                + rescueOrderMapper.countPendingTechnicianConfirmation(technician.getId());
            technicianAppointmentChangeCount = appointmentChangeMapper.countPendingForTechnician(technician.getId());
        }
        return AppAttentionSummaryVO.builder()
            .notificationUnreadCount(notificationMapper.countUnread(userId))
            .ownerPendingAppointmentChangeCount(appointmentChangeMapper.countPendingForOwner(userId))
            .technicianPendingOrderConfirmationCount(technicianOrderCount)
            .technicianPendingAppointmentChangeCount(technicianAppointmentChangeCount)
            .build();
    }
}
