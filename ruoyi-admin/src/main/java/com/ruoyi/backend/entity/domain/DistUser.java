package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.ruoyi.backend.enums.DistUserLevel;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.util.Date;

/**
 * 分销组织用户。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_user")
public class DistUser extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String username;

    private String realName;

    private String idCardNo;

    private String email;

    private String phone;

    /**
     * App 端手机号密码登录使用的 BCrypt 密码。
     * 该字段只用于服务端校验，不允许通过登录、个人信息等接口序列化返回给前端。
     */
    @JsonIgnore
    private String password;

    private String avatar;

    private DistUserRoleType roleType;

    private DistUserLevel level;

    private Long parentId;

    private Long referrerId;

    private String promotionCode;

    private Long storeId;

    private Boolean isStoreEmployee;

    private String openid;

    /**
     * true=停用，false=启用。
     */
    private Boolean status;

    private Long sysUserId;

    private Long permissionRoleId;

    private String provinceName;

    private String cityName;

    private String districtName;

    /**
     * active/suspended/transferred/left
     */
    private String jobStatus;

    private Integer permissionVersion;

    private String permissionResetBy;
    /**
     * 最近权限重置时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date permissionResetTime;

    /**
     * 最近层级迁移时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date lastTransferTime;

}
