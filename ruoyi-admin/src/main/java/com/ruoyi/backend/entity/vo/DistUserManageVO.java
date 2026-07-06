package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

@Data
public class DistUserManageVO {

    private Long id;

    private String username;

    private String realName;

    private String phone;

    private String email;

    private String idCardNo;

    private String avatar;

    private String roleType;

    private Integer level;

    private Long parentId;

    private String parentName;

    private Long storeId;

    private String storeName;

    private Boolean isStoreEmployee;

    private Boolean status;

    private String jobStatus;

    private String provinceName;

    private String cityName;

    private String districtName;

    private Integer permissionVersion;

    private String permissionResetBy;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date permissionResetTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date lastTransferTime;

    private Long sysUserId;

    private Long permissionRoleId;

    private String permissionRoleName;

    private String permissionRoleKey;

    private String remark;

    private Long subordinateCount;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}
