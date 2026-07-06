package com.ruoyi.backend.entity.vo;

import lombok.Data;

@Data
public class DistUserDashboardVO {

    private Long totalCount;

    private Long enabledCount;

    private Long disabledCount;

    private Long activeCount;

    private Long provinceCount;

    private Long cityCount;

    private Long districtCount;

    private Long storeCount;

    private Long salesmanCount;
}
