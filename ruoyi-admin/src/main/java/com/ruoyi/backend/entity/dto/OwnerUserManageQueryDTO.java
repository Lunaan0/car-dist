package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 车主后台列表查询条件。 */
@Data
public class OwnerUserManageQueryDTO {
    private Integer pageNum = 1;
    private Integer pageSize = 10;
    private String keyword;
    private String phone;
    private Boolean status;
    private String provinceName;
    private String cityName;
    private String districtName;
}
