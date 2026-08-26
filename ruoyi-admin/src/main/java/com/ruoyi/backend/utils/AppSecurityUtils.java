package com.ruoyi.backend.utils;

import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.AppLoginUser;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * App 端 Spring Security 登录态工具。
 *
 * <p>后台管理端使用的是 RuoYi 自带的 LoginUser，App 端登录后放入 SecurityContext 的 principal
 * 是 AppLoginUser。这里显式判断 principal 类型，避免 App 接口误读后台管理端登录态，也避免后台接口依赖
 * App 用户上下文。</p>
 */
public class AppSecurityUtils {

    private AppSecurityUtils() {
    }

    /**
     * 获取当前 App 登录用户快照。
     *
     * <p>如果当前请求没有 App token，或者 SecurityContext 中是后台管理端 LoginUser，
     * 这里都会返回 null。调用方据此决定接口是否允许匿名访问。</p>
     */
    public static AppLoginUser getAppLoginUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof AppLoginUser) {
            return (AppLoginUser) principal;
        }
        return null;
    }

    /**
     * 获取当前 App 分销用户 ID，未登录时返回 null。
     */
    public static Long getDistUserId() {
        AppLoginUser loginUser = getAppLoginUser();
        if (loginUser == null) {
            return null;
        }
        // 兼容早期/缓存反序列化时只保留用户快照的会话；快照来自同一枚 App token，
        // 不接受请求参数或后台 SecurityUtils 提供的用户 ID，避免身份边界被绕过。
        if (loginUser.getDistUserId() != null) {
            return loginUser.getDistUserId();
        }
        DistUser snapshot = loginUser.getDistUser();
        return snapshot == null ? null : snapshot.getId();
    }

    /**
     * 获取当前 App 分销用户快照，未登录时返回 null。
     */
    public static DistUser getDistUser() {
        AppLoginUser loginUser = getAppLoginUser();
        return loginUser == null ? null : loginUser.getDistUser();
    }

    /**
     * 获取必须登录的 App 分销用户 ID。
     *
     * <p>需要 App 用户身份的接口统一调用该方法，缺失 App 登录态时抛出业务异常，
     * 避免 controller/service 到处散落 null 判断和不一致的错误文案。</p>
     */
    public static Long getRequiredDistUserId() {
        Long distUserId = getDistUserId();
        if (distUserId == null) {
            throw new ServiceException("未获取到 App 用户信息，请登录后重试");
        }
        return distUserId;
    }

    /**
     * 以已鉴权的 App token 解析当前用户，忽略历史接口遗留的请求用户 ID。
     *
     * <p>客户端可任意构造请求参数，因此它不能作为身份或数据归属校验依据。保留参数仅是为了
     * 让尚未移除该字段的客户端能够平滑升级；没有有效 App token 时仍必须拒绝请求。</p>
     */
    public static Long resolveDistUserId(Long ignoredRequestUserId) {
        // 请求参数可被客户端任意伪造，不能作为 App 用户身份依据；始终以已鉴权令牌为准。
        return getRequiredDistUserId();
    }
}
