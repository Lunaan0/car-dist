package com.ruoyi.backend.service;

import com.ruoyi.system.service.ISysConfigService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AppCommonServiceTest {

    @Test
    void shouldTrimConfiguredNoticeText() {
        ISysConfigService configService = mock(ISysConfigService.class);
        when(configService.selectConfigByKey("app.auth.noticeBarText")).thenReturn("  系统公告  ");

        assertEquals("系统公告", new AppCommonService(configService).getNoticeBarText());
    }

    @Test
    void shouldReturnEmptyTextWhenNoticeIsMissing() {
        ISysConfigService configService = mock(ISysConfigService.class);
        when(configService.selectConfigByKey("app.auth.noticeBarText")).thenReturn(null);

        assertEquals("", new AppCommonService(configService).getNoticeBarText());
    }
}
