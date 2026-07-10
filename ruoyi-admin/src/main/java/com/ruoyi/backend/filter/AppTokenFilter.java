package com.ruoyi.backend.filter;

import com.ruoyi.backend.context.AppUserContext;
import com.ruoyi.backend.entity.dto.AppLoginUser;
import com.ruoyi.backend.service.AppTokenService;
import com.ruoyi.common.utils.StringUtils;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@Order(1)
@RequiredArgsConstructor
public class AppTokenFilter extends OncePerRequestFilter {

    private static final String APP_TOKEN_HEADER = "App-Authorization";
    private static final String AUTHORIZATION_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    private final AppTokenService appTokenService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            String token = resolveToken(request);
            if (StringUtils.isNotEmpty(token)) {
                AppLoginUser loginUser = appTokenService.getLoginUser(token);
                if (loginUser != null) {
                    AppUserContext.setDistUserId(loginUser.getDistUserId());
                    AppUserContext.setDistUser(loginUser.getDistUser());
                }
            }
            chain.doFilter(request, response);
        } finally {
            AppUserContext.clear();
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
}
