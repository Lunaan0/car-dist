package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.ruoyi.server.enums.DistUserLevel;
import com.ruoyi.server.enums.DistUserRoleType;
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

    /**
     * 身份证号只用于服务端身份核验；实体被直接作为响应对象时不得序列化到客户端。
     */
    @JsonIgnore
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

    /** 账号代表的工商主体；门店和业务员通常对应门店主体，省/市/区代对应各自公司主体。 */
    private Long companyId;

    /** 仅用于 App 登录和个人档案展示的主体快照，不落库。 */
    @TableField(exist = false)
    private String companyName;

    @TableField(exist = false)
    private String companyType;

    private Boolean isStoreEmployee;

    /**
     * 微信账号绑定标识仅供服务端鉴权和账号关联使用，不能随用户实体响应下发。
     */
    @JsonIgnore
    private String openid;

    /** 微信开放平台移动应用的 openid，与小程序 openid 分开保存。 */
    @JsonIgnore
    private String wechatAppOpenid;

    /** 跨同一开放平台主体的小程序/App 联合标识（微信未返回时为空）。 */
    @JsonIgnore
    private String wechatUnionid;

    /**
     * 车主晋升为业务员后是否仍保留车主微信入口。
     *
     * <p>晋升只更新当前 dist_user 记录，不复制账号。数据库角色用于业务员权限，
     * 本字段用于识别同一账号通过微信登录时仍应进入车主端。</p>
     */
    @JsonIgnore
    private Boolean ownerWechatEnabled;

    /**
     * true=停用，false=启用。
     */
    private Boolean status;

    private Long sysUserId;

    private String provinceName;

    private String cityName;

    private String districtName;

    /**
     * active/suspended/transferred/left
     */
    private String jobStatus;

    /**
     * 最近一次成功签发 App token 的时间。
     *
     * <p>该字段用于下一次登录时计算“上次登录时间”，不能直接作为当前会话的展示值：
     * 本次登录成功后数据库会立即更新为本次时间，而页面应展示更新前的历史值。</p>
     */
    @JsonIgnore
    private Date lastLoginTime;

    
    /**
     * 最近权限重置时间
     */
    /**
     * 最近层级迁移时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date lastTransferTime;

    /**
     * 手机号区号：86/852/853/886。内地历史数据默认 86。
     */
    private String phoneRegion;

    /**
     * 证件类型：MAINLAND_ID/HK_MO_PERMIT/TW_PERMIT/RESIDENCE_PERMIT；NULL 视为内地身份证。
     */
    private String idCardType;

    /**
     * 港澳台实名人工审核状态：AUTO_VERIFIED/PENDING/APPROVED/REJECTED；NULL 视为 AUTO_VERIFIED。
     */
    private String auditStatus;

    /**
     * 审核备注/驳回原因。
     */
    private String auditRemark;

    /**
     * 港澳台证件照 objectKey，正反面逗号分隔，最多 2 张。
     * 与 idCardNo 同级敏感，禁止序列化下发。
     */
    @JsonIgnore
    private String idCardImages;

}
