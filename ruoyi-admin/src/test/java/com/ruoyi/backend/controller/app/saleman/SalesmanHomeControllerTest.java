package com.ruoyi.backend.controller.app.saleman;

import com.ruoyi.backend.entity.dto.AppLoginUser;
import com.ruoyi.backend.entity.vo.AppWorkbenchVO;
import com.ruoyi.backend.service.AppWorkbenchService;
import com.ruoyi.backend.service.IDistUserBankCardService;
import com.ruoyi.backend.service.SalesmanBusinessDataService;
import com.ruoyi.backend.service.SalesmanNotificationService;
import com.ruoyi.backend.service.SalesmanWithdrawalService;
import com.ruoyi.common.core.domain.AjaxResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SalesmanHomeControllerTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldReuseWorkbenchAggregationForAuthenticatedSalesman() {
        AppLoginUser loginUser = new AppLoginUser();
        loginUser.setDistUserId(8L);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));

        AppWorkbenchService appWorkbenchService = mock(AppWorkbenchService.class);
        AppWorkbenchVO workbench = AppWorkbenchVO.builder().build();
        when(appWorkbenchService.getWorkbench(8L)).thenReturn(workbench);

        AjaxResult result = new SalesmanHomeController(appWorkbenchService, mock(SalesmanBusinessDataService.class),
            mock(IDistUserBankCardService.class), mock(SalesmanWithdrawalService.class),
            mock(SalesmanNotificationService.class)).getHome();

        assertSame(workbench, result.get(AjaxResult.DATA_TAG));
        verify(appWorkbenchService).getWorkbench(8L);
    }
}
