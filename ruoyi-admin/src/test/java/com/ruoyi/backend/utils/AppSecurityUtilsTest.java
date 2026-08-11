package com.ruoyi.backend.utils;

import com.ruoyi.backend.entity.dto.AppLoginUser;
import com.ruoyi.backend.entity.dto.AppSmsCodeSendDTO;
import com.ruoyi.extend.controller.AppRustfsController;
import com.ruoyi.extend.config.WeChatProperties;
import com.ruoyi.backend.controller.app.AppUserController;
import com.ruoyi.backend.service.AppMineService;
import com.ruoyi.backend.service.CarModelCoverPresignService;
import com.ruoyi.backend.service.ServiceTechnicianCertificateService;
import com.ruoyi.backend.service.AppPromotionService;
import com.ruoyi.backend.service.AppUserProfileService;
import com.ruoyi.backend.service.IAppAuthService;
import com.ruoyi.backend.service.IDistUserReminderSettingService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.service.ObjectStorageDirectUploadService;
import com.ruoyi.extend.service.ObjectStorageService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.multipart.MultipartFile;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class AppSecurityUtilsTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldIgnoreRequestUserIdAndUseAuthenticatedAppUser() {
        AppLoginUser loginUser = new AppLoginUser();
        loginUser.setDistUserId(8L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));

        assertEquals(8L, AppSecurityUtils.resolveDistUserId(99L));
    }

    @Test
    void shouldRejectRequestUserIdWhenAppTokenIsMissing() {
        assertThrows(ServiceException.class, () -> AppSecurityUtils.resolveDistUserId(99L));
    }

    @Test
    void shouldRejectAnonymousUpdatePhoneSmsRequest() {
        IDistUserService userService = mock(IDistUserService.class);
        AppMineService mineService = mock(AppMineService.class);
        AppUserProfileService profileService = mock(AppUserProfileService.class);
        IAppAuthService authService = mock(IAppAuthService.class);
        IDistUserReminderSettingService reminderSettingService = mock(IDistUserReminderSettingService.class);
        AppPromotionService promotionService = mock(AppPromotionService.class);
        WeChatProperties weChatProperties = mock(WeChatProperties.class);
        AppUserController controller = new AppUserController(
            userService, mineService, profileService, authService, reminderSettingService, promotionService,
            weChatProperties);
        AppSmsCodeSendDTO dto = new AppSmsCodeSendDTO();
        dto.setPhone("13800138000");

        assertThrows(ServiceException.class, () -> controller.sendUpdatePhoneSmsCode(dto));
        verifyNoInteractions(authService);
    }

    @Test
    void shouldRejectAnonymousLegacyUploadBeforeAccessingStorage() {
        ObjectStorageService storageService = mock(ObjectStorageService.class);
        ObjectStorageDirectUploadService directUploadService = mock(ObjectStorageDirectUploadService.class);
        CarModelCoverPresignService carModelCoverPresignService = mock(CarModelCoverPresignService.class);
        ServiceTechnicianCertificateService technicianCertificateService = mock(ServiceTechnicianCertificateService.class);
        AppRustfsController controller = new AppRustfsController(
            storageService, directUploadService, carModelCoverPresignService, technicianCertificateService);

        assertThrows(ServiceException.class, () -> controller.legacyUpload(mock(MultipartFile.class)));
        verifyNoInteractions(storageService, directUploadService, carModelCoverPresignService, technicianCertificateService);
    }
}
