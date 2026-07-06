package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

@Data
public class DistPermissionRoleVO {

    private Long id;

    private String roleName;

    private String roleKey;

    private Integer roleSort;

    private String status;

    private String applicableLevels;

    private String applicableRoleTypes;

    private String dataScope;

    private Boolean strictLevel;

    private Boolean strictRegion;

    private Long boundUserCount;

    private String remark;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}
