package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 后台牌证工单分页筛选条件。 */
@Data
public class CarOrderLicensePageDTO {
    private Integer pageNum = 1;
    private Integer pageSize = 10;
    private String licenseStatus;
    private String orderNo;
    private String keyword;
    private Long handlerSysUserId;
}
