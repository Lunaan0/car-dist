package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.service.AppCommonService;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.service.ISysConfigService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * @author Liuwl
 * @since 2026/7/9
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AppCommonServiceImpl implements AppCommonService {
    private final ISysConfigService sysConfigService;
    private static final String NOTICE_BAR_CONFIG_KEY = "app.auth.noticeBarText";

    /**
     * 获取app端首页公众栏信息
     * @return
     */
    @Override
    public String getNoticeBarText() {
        String noticeBarText = sysConfigService.selectConfigByKey(NOTICE_BAR_CONFIG_KEY);
        return StringUtils.isNotEmpty(noticeBarText) ? noticeBarText.trim() : StringUtils.EMPTY;
    }
}
