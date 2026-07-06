package com.ruoyi.backend.entity.dto;

import lombok.Data;

@Data
public class DistUserManageQueryDTO {

    private Integer pageNum = 1;

    private Integer pageSize = 10;

    private String keyword;

    private String phone;

    private String roleType;

    private Integer level;

    private Boolean status;

    private String jobStatus;

    private Long parentId;

    private Long storeId;

    private Long treeNodeId;

    private String provinceName;

    private String cityName;

    private String districtName;
}
