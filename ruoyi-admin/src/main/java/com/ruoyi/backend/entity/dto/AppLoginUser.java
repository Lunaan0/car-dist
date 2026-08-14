package com.ruoyi.backend.entity.dto;

import com.ruoyi.backend.entity.domain.DistUser;
import lombok.Data;

@Data
public class AppLoginUser {
    /** 登录token */
    private String token;
    /** 分销用户ID */
    private Long distUserId;
    /** 用户信息快照 */
    private DistUser distUser;
    /** 本次会话的入口角色，区分同一账号的车主微信会话和业务员密码会话。 */
    private String appRole;
    /** 登录时间 */
    private Long loginTime;
    /**
     * 当前会话创建前的最近一次成功登录时间戳，单位毫秒。
     * 首次登录以及升级前已签发的旧 token 没有该值。
     */
    private Long previousLoginTime;
    /** 过期时间 */
    private Long expireTime;
}
