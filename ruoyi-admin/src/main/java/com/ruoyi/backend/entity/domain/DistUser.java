package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;
import java.io.Serializable;

import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 分销用户表（C端六级分销体系）
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_user")
public class DistUser extends BaseEntity {


    /**
     * 分销用户ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 用户名/昵称
     */
    private String username;

    /**
     * 手机号（登录凭证）
     */
    private String phone;

    /**
     * 头像地址
     */
    private String avatar;

    /**
     * 角色类型：owner-车主,salesman-业务员,store-门店,district_agent-区代,city_agent-市代,province_agent-省代,admin-总部
     */
    private String roleType;

    /**
     * 代理层级（0=车主不入佣金链, 1=业务员, 2=门店, 3=区代, 4=市代, 5=省代, 6=总部）
     */
    private Integer level;

    /**
     * 直接上级分销用户ID
     */
    private Long parentId;

    /**
     * 推广人dist_user.id（谁带来的这个用户）
     */
    private Long referrerId;

    /**
     * 专属推荐码，LC开头
     */
    private String promotionCode;

    /**
     * 所属门店ID
     */
    private Long storeId;

    /**
     * 是否门店正式员工（0否 1是）
     */
    private String isStoreEmployee;

    /**
     * 微信openid
     */
    private String openid;

    /**
     * 帐号状态（0正常 1停用）
     */
    private String status;

    /**
     * 关联后台sys_user.user_id（门店管理员专用）
     */
    private Long sysUserId;


}
