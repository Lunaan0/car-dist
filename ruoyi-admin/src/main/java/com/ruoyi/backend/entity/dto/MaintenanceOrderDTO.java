package com.ruoyi.backend.entity.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * @author Liuwl
 * @since 2026/7/2
 */
@Data
public class MaintenanceOrderDTO {
    /* 选取的上门服务ids */
    private List<Long> serviceIds;
    /* 预约的上门时间 */
    private LocalDateTime appointmentDate;
    /* 预约的时段 */
    private String appointmentTime;
    /* 完整的地址 */
    private String fullAddress;
}
