package com.ruoyi.backend.service;


import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.service.ISysConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * App 公共信息服务。
 *
 * <p>当前仅封装公告栏配置读取，没有可替换实现或额外持久化层，因此直接使用具体服务类，
 * 避免为单方法链路维护一组无业务价值的接口和实现类。</p>
 */
@Service
@RequiredArgsConstructor
public class AppCommonService {

    private static final String NOTICE_BAR_CONFIG_KEY = "app.auth.noticeBarText";

    private final ISysConfigService sysConfigService;

    /**
     * 获取 App 首页公告栏文案。配置不存在或只有空白字符时统一返回空字符串，
     * 使前端可以直接按空值隐藏公告区域。
     */
    public String getNoticeBarText() {
        String noticeBarText = sysConfigService.selectConfigByKey(NOTICE_BAR_CONFIG_KEY);
        return StringUtils.isNotEmpty(noticeBarText) ? noticeBarText.trim() : StringUtils.EMPTY;
    }
}
