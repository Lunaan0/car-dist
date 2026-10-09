package com.ruoyi.server.filter;

import com.ruoyi.server.entity.dto.AppLoginUser;
import com.ruoyi.server.service.AppTokenService;
import com.ruoyi.common.utils.StringUtils;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;

@Component
@Order(1)
@RequiredArgsConstructor
public class AppTokenFilter extends OncePerRequestFilter {

    private static final String APP_TOKEN_HEADER = "App-Authorization";
    private static final String AUTHORIZATION_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    private final AppTokenService appTokenService;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String servletPath = request.getServletPath();
        if (servletPath.startsWith("/pay/notify/")) return true;
        return !("/app".equals(servletPath) || servletPath.startsWith("/app/")
                || "/pay".equals(servletPath) || servletPath.startsWith("/pay/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean appAuthenticationSet = false;
        try {
            String token = resolveToken(request);
            String path = request.getServletPath();
            if (StringUtils.isEmpty(token) && ("/app/payments".equals(path)
                    || path.startsWith("/app/payments/") || "/pay".equals(path)
                    || path.startsWith("/pay/"))) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write("{\"code\":401,\"msg\":\"请登录后重试\"}");
                return;
            }
            if (StringUtils.isNotEmpty(token)) {
                AppLoginUser loginUser = appTokenService.getLoginUser(token);
                if (loginUser != null) {
                    /*
                     * App 端和后台管理端使用不同的 principal 类型：
                     * - 后台管理端仍由 JwtAuthenticationTokenFilter 写入 LoginUser；
                     * - App 端这里只写入 AppLoginUser，controller 通过 AppSecurityUtils 读取。
                     * 这样既接入 Spring Security 的标准上下文，也能避免把后台用户误当成 App 用户。
                     */
                    UsernamePasswordAuthenticationToken authenticationToken =
                            new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
                    authenticationToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authenticationToken);
                    appAuthenticationSet = true;
                } else if (!isAnonymousAuthPath(request.getServletPath())) {
                    // A revoked App token must fail as 401 instead of falling through as an
                    // anonymous /app request. uni-app then clears its local session and
                    // returns to the login page on the next operation or foreground check.
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write("{\"code\":401,\"msg\":\"登录状态已失效，请重新登录\"}");
                    return;
                }
            }
            chain.doFilter(request, response);
        } finally {
            if (appAuthenticationSet) {
                SecurityContextHolder.clearContext();
            }
        }
    }

    private String resolveToken(HttpServletRequest request) {
        String token = request.getHeader(APP_TOKEN_HEADER);
        if (StringUtils.isNotEmpty(token)) {
            return token;
        }
        String authorization = request.getHeader(AUTHORIZATION_HEADER);
        if (StringUtils.isNotEmpty(authorization) && authorization.startsWith(BEARER_PREFIX)) {
            // 兼容 uni-app 和调试工具里更常见的 Authorization: Bearer xxx 写法；
            // 实际存入 Redis 的 App token 不带 Bearer 前缀，取出时需要剥离。
            return authorization.substring(BEARER_PREFIX.length());
        }
        return authorization;
    }

    /**
     * These endpoints create or clear a session and must still work when the
     * client happens to carry a stale token in its default request headers.
     */
    private boolean isAnonymousAuthPath(String servletPath) {
            return "/app/login".equals(servletPath)
            || "/app/register".equals(servletPath)
            || "/app/register/stores".equals(servletPath)
            || "/app/register/sms-code/send".equals(servletPath)
            || "/app/phone-auth/mobile".equals(servletPath)
            || "/app/logout".equals(servletPath);
    }
}
