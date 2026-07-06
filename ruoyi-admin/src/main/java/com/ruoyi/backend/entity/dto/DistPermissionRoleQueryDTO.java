package com.ruoyi.backend.entity.dto;

import lombok.Data;

@Data
public class DistPermissionRoleQueryDTO {

    private Integer pageNum;

    private Integer pageSize;

    private String keyword;

    private String status;

    private Integer level;

    private String roleType;

    private String dataScope;
}
