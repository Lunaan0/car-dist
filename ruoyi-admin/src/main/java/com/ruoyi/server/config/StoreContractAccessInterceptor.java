package com.ruoyi.server.config;

import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.service.IDistStoreService;
import com.ruoyi.server.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import static com.ruoyi.server.utils.AppSecurityUtils.getDistUserId;

/** 未签约的门店账号可以读取个人合同状态，其余门店业务接口须等待合作合同生效。 */
@Component
@RequiredArgsConstructor
public class StoreContractAccessInterceptor implements HandlerInterceptor {

    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Long userId = getDistUserId();
        if (userId == null) return true;

        DistUser user = distUserService.getById(userId);
        if (user == null || user.getRoleType() != DistUserRoleType.STORE) return true;
        String path = request.getRequestURI();
        if (path != null && path.endsWith("/app/store/mine/info")) return true;

        DistStore store = user.getStoreId() == null ? null : distStoreService.getById(user.getStoreId());
        if (store == null || !"0".equals(store.getStatus())
            || !"signed".equalsIgnoreCase(store.getContractStatus())) {
            throw new ServiceException("门店合作合同尚未生效，请先完成签约");
        }
        return true;
    }
}
