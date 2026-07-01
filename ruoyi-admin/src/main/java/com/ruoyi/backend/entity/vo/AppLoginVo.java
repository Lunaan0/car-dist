package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.entity.domain.DistUser;
import lombok.Data;

@Data
public class AppLoginVo {
    /** 登录token */
    private String token;
    /** 是否需要注册（新用户） */
    private Boolean needRegister;
    /** openid（新用户注册时用） */
    private String openid;
    /** 用户信息（已注册用户） */
    private DistUser distUser;
}
