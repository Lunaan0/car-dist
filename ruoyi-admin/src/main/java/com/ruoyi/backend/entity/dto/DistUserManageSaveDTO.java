package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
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

    /**
     * 后台新增/编辑组织账号时的手机号，必须为大陆手机号：
     * 1 开头、第二位 3-9、共 11 位，与前端 dist-form-rules 的 PHONE_PATTERN 保持一致，
     * 避免前端校验被绕过或直接调接口写入脏数据。
     */
    @NotBlank(message = "手机号不能为空")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确，应为1开头且第二位为3-9的11位号码")
    private String phone;

    /**
     * App 端手机号密码登录密码。
     * 仅新增组织账号时写入；普通档案编辑不会修改密码，重置密码必须调用独立凭据接口。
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

    /** 后台明确维护账号代表的分公司主体；门店/业务员可按门店主体自动校验。 */
    private Long companyId;

    private Boolean isStoreEmployee;

    private Boolean status;

    private Long sysUserId;

    private String provinceName;

    private String cityName;

    private String districtName;

    @NotBlank(message = "在岗状态不能为空")
    private String jobStatus;

    private String remark;
}
