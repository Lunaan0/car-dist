package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.service.AppCommonService;
import com.ruoyi.common.core.domain.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author Liuwl
 * @since 2026/7/9
 */
@Tag(name = "AppCommon", description = "App 端获取普通信息")
@RestController
@RequestMapping("/app/common")
@RequiredArgsConstructor
public class AppCommonController {
    private final AppCommonService appCommonService;
    @Operation(summary = "获取 App 公告栏文案", description = "返回 App 首页公告栏滚动展示文案，内容来源于后台消息与通知全局配置。")
    @GetMapping("/notice-bar")
    public Result<String> getNoticeBarText() {
        return Result.success(appCommonService.getNoticeBarText());
    }
}
