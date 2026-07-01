package com.ruoyi.backend.entity.model;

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
    /** 登录时间 */
    private Long loginTime;
    /** 过期时间 */
    private Long expireTime;
}
