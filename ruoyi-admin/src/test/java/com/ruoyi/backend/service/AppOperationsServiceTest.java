package com.ruoyi.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.DistAppVersion;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.AppFeedbackCreateDTO;
import com.ruoyi.backend.entity.vo.AppVersionCheckVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistAppConfigMapper;
import com.ruoyi.backend.mapper.DistAppFeedbackMapper;
import com.ruoyi.backend.mapper.DistAppVersionMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.service.ObjectStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AppOperationsServiceTest {
    @Mock DistAppConfigMapper configMapper; @Mock DistAppVersionMapper versionMapper; @Mock DistAppFeedbackMapper feedbackMapper;
    @Mock IDistUserService userService; @Mock IDistStoreService storeService; @Mock ObjectStorageService storageService;
    private AppOperationsService service;
    @BeforeEach void setUp() { service = new AppOperationsService(configMapper, versionMapper, feedbackMapper, userService, storeService, storageService, new ObjectMapper()); }

    @Test void versionCheckShouldReturnOnlyNewPublishedVersion() {
        DistAppVersion version = new DistAppVersion(); version.setPlatform("android"); version.setVersionName("1.1.0"); version.setVersionCode(110L); version.setPackageObjectKey("app-release/app.apk"); version.setForceUpdate(true);
        when(versionMapper.selectOne(any())).thenReturn(version); when(storageService.getPublicObjectUrl("app-release/app.apk")).thenReturn("https://cdn/app.apk");
        AppVersionCheckVO result = service.checkVersion("android", 100L);
        assertTrue(result.getUpdateAvailable()); assertTrue(result.getForceUpdate()); assertEquals("https://cdn/app.apk", result.getDownloadUrl());
    }

    @Test void feedbackMustRejectAnotherUsersAttachmentDirectory() {
        DistUser user = new DistUser(); user.setId(8L); user.setUsername("业务员"); user.setRoleType(DistUserRoleType.SALESMAN); when(userService.getById(8L)).thenReturn(user);
        AppFeedbackCreateDTO dto = new AppFeedbackCreateDTO(); dto.setCategory("功能异常"); dto.setContent("无法提交"); dto.setAttachmentObjectKeys(List.of("feedback/9/image.png"));
        assertThrows(ServiceException.class, () -> service.createFeedback(8L, dto));
    }

    @Test void versionCheckMustRejectNonHttpsDownloadUrl() {
        DistAppVersion version = new DistAppVersion(); version.setPlatform("android"); version.setVersionName("1.1.0"); version.setVersionCode(110L); version.setPackageObjectKey("app-release/app.apk");
        when(versionMapper.selectOne(any())).thenReturn(version); when(storageService.getPublicObjectUrl("app-release/app.apk")).thenReturn("http://cdn/app.apk");
        assertThrows(ServiceException.class, () -> service.checkVersion("android", 100L));
    }
}
