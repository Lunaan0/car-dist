package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DistUserManageSaveDTO {

    private Long id;

    @NotBlank(message = "账号名称不能为空")
    private String username;

    @NotBlank(message = "真实姓名不能为空")
    private String realName;

    private String idCardNo;

    private String email;

    @NotBlank(message = "手机号不能为空")
    private String phone;

    /**
     * App 端手机号密码登录密码。
     * 新增或编辑组织账号时传入才会写入；编辑时留空表示不修改原密码。
     */
    private String password;

    private String avatar;

    @NotBlank(message = "角色类型不能为空")
    private String roleType;

    @NotNull(message = "组织层级不能为空")
    private Integer level;

    private Long parentId;

    private Long referrerId;

    private String promotionCode;

    private Long storeId;

    private Boolean isStoreEmployee;

    private Boolean status;

    private Long sysUserId;

    private Long permissionRoleId;

    private String provinceName;

    private String cityName;

    private String districtName;

    @NotBlank(message = "在岗状态不能为空")
    private String jobStatus;

    private String remark;
}
