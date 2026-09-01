package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/** 车主后台资料编辑参数。只承载允许后台维护的资料字段，不包含账号关系字段。 */
@Data
public class OwnerUserManageSaveDTO {
    @NotNull(message = "车主用户ID不能为空")
    private Long id;

    @NotBlank(message = "账号名称不能为空")
    private String username;

    @NotBlank(message = "真实姓名不能为空")
    private String realName;

    private String idCardNo;
    private String email;

    @NotBlank(message = "手机号不能为空")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确，应为1开头且第二位为3-9的11位号码")
    private String phone;

    private String avatar;
    private String provinceName;
    private String cityName;
    private String districtName;
    private Boolean status;
    private String remark;
}
