package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.vo.AppWechatAdSlotVO;
import com.ruoyi.backend.entity.dto.AppLoginUser;
import com.ruoyi.backend.entity.dto.AppWechatAdRuntimeReportDTO;
import com.ruoyi.backend.service.IDistWechatAdSlotService;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.exception.ServiceException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;

class AppWechatAdSlotControllerTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldReturnOnlyServiceResolvedEnabledSlot() {
        IDistWechatAdSlotService service = mock(IDistWechatAdSlotService.class);
        AppWechatAdSlotVO slot = new AppWechatAdSlotVO();
        slot.setSlotCode("HOME_BANNER");
        when(service.getEnabledForApp("HOME_BANNER")).thenReturn(slot);
        setAppLoginUser();
        AppWechatAdSlotController controller = new AppWechatAdSlotController(service);

        AjaxResult result = controller.getEnabledSlot("HOME_BANNER");

        assertSame(slot, result.get(AjaxResult.DATA_TAG));
        verify(service).getEnabledForApp("HOME_BANNER");
    }

    @Test
    void shouldRejectAnonymousSlotRead() {
        IDistWechatAdSlotService service = mock(IDistWechatAdSlotService.class);
        AppWechatAdSlotController controller = new AppWechatAdSlotController(service);

        assertThrows(ServiceException.class, () -> controller.getEnabledSlot("HOME_BANNER"));
    }

    @Test
    void shouldForwardAuthenticatedRuntimeReport() {
        IDistWechatAdSlotService service = mock(IDistWechatAdSlotService.class);
        AppWechatAdSlotController controller = new AppWechatAdSlotController(service);
        AppWechatAdRuntimeReportDTO report = new AppWechatAdRuntimeReportDTO();
        report.setRuntimeStatus("ERROR");
        report.setErrorCode("1004");
        setAppLoginUser();

        controller.reportRuntimeStatus("HOME_BANNER", report);

        verify(service).reportRuntimeStatus("HOME_BANNER", report);
    }

    private void setAppLoginUser() {
        AppLoginUser loginUser = new AppLoginUser();
        loginUser.setDistUserId(1L);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
    }
}
