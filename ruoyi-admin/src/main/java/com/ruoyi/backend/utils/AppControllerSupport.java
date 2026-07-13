package com.ruoyi.backend.utils;

import com.ruoyi.backend.utils.AppSecurityUtils;

/**
 * App 侧 controller 通用基类。
 *
 * <p>这里只封装协议层读取 App 登录态的入口，业务 service 仍接收明确的 distUserId，
 * 不直接感知 Spring Security、token header 或联调 userId 参数。</p>
 */
public abstract class AppControllerSupport {

    /**
     * 获取必须登录的 App 分销用户 ID。
     */
    protected Long getRequiredDistUserId() {
        return AppSecurityUtils.getRequiredDistUserId();
    }

    /**
     * 解析 App 分销用户 ID，兼容少量保留 userId 调试参数的接口。
     */
    protected Long resolveUserId(Long requestUserId) {
        return AppSecurityUtils.resolveDistUserId(requestUserId);
    }
}
