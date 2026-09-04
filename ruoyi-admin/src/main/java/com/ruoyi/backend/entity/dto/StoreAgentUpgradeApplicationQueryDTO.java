package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 门店升级代理（区域公司资格）后台申请查询条件。 */
@Data
public class StoreAgentUpgradeApplicationQueryDTO {
    private Integer pageNum = 1;
    private Integer pageSize = 20;
    private String status;
    private String targetLevel;
    private String keyword;
    private String provinceName;
    private String cityName;
    private String districtName;
}
