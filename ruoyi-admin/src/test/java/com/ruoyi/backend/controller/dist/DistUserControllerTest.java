package com.ruoyi.backend.controller.dist;

import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.service.AppTokenService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DistUserControllerTest {

    @Test
    void shouldVerifyAccessScopeBeforeForceLogout() {
        IDistUserService userService = mock(IDistUserService.class);
        AppTokenService tokenService = mock(AppTokenService.class);
        DistUserController controller = new DistUserController(userService, tokenService);
        when(userService.getManageInfo(18L)).thenThrow(new ServiceException("无权访问当前组织成员数据"));

        assertThrows(ServiceException.class, () -> controller.forceLogout(18L));

        verify(userService).getManageInfo(18L);
        verify(tokenService, never()).forceLogout(18L);
    }

    @Test
    void shouldForceLogoutAfterAccessibleUserIsVerified() {
        IDistUserService userService = mock(IDistUserService.class);
        AppTokenService tokenService = mock(AppTokenService.class);
        DistUserController controller = new DistUserController(userService, tokenService);
        when(userService.getManageInfo(19L)).thenReturn(new DistUser());

        controller.forceLogout(19L);

        verify(userService).getManageInfo(19L);
        verify(tokenService).forceLogout(19L);
    }
}
