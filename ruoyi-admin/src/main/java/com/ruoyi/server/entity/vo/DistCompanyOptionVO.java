package com.ruoyi.server.entity.vo;

import lombok.Data;

/** 分销用户和合同主体选择器使用的精简选项。 */
@Data
public class DistCompanyOptionVO {
    private Long id;
    private Long parentId;
    private String companyName;
    private String companyType;
    private Long storeId;
    private String provinceName;
    private String cityName;
    private String districtName;
    private String qizongOrganizationOpenId;
    private String qizongStatus;
    private String label;
}
