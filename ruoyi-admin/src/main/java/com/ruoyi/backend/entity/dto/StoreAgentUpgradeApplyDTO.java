package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 门店提交代理升级申请。代理级别由后台审核时最终确定。 */
@Data
public class StoreAgentUpgradeApplyDTO {
    private String provinceName;
    private String cityName;
    private String districtName;
}
