package com.ruoyi.backend.filter;

import com.ruoyi.backend.context.AppUserContext;
import com.ruoyi.backend.entity.model.AppLoginUser;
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

    private final AppTokenService appTokenService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            String token = request.getHeader(APP_TOKEN_HEADER);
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
}
