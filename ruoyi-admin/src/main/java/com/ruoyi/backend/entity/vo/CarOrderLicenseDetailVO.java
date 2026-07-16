package com.ruoyi.backend.entity.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;
import java.util.List;

/** 牌证工单详情，包含订单快照、资料台账和不可覆盖的办理时间线。 */
@Data
@EqualsAndHashCode(callSuper = true)
public class CarOrderLicenseDetailVO extends CarOrderLicensePageVO {
    private Long vehicleId;
    private String acceptanceNo;
    private String acceptanceVoucherObjectKey;
    private String selectionMode;
    private LocalDateTime selectionTime;
    private String drivingLicenseNo;
    private String drivingLicenseObjectKey;
    private String registrationArchiveObjectKey;
    private LocalDateTime archiveTime;
    private List<CarOrderLicenseMaterialVO> materials;
    private List<CarOrderLicenseEventVO> events;
}
