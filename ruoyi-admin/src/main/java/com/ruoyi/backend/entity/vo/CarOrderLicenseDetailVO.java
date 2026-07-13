package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.entity.domain.CarOrderFlowLog;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/** 牌证工单详情，包含订单快照与全部上牌过程追溯。 */
@Data
public class CarOrderLicenseDetailVO extends CarOrderLicensePageVO {
    private Long vehicleId;
    private String materialRemark;
    private String materialUrls;
    private String acceptanceNo;
    private String acceptanceVoucherUrl;
    private String selectionMode;
    private LocalDateTime selectionTime;
    private String drivingLicenseNo;
    private String drivingLicenseUrl;
    private String registrationArchiveUrls;
    private LocalDateTime archiveTime;
    private List<CarOrderFlowLog> flowLogs;
}
