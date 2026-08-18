package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.service.AppAttentionSummaryService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** App 底部导航和“我的”页面使用的提醒汇总。 */
@Tag(name = "AppAttentionSummary", description = "App 站内未读消息与业务待处理数量汇总")
@RestController
@RequestMapping("/app/attention-summary")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class AppAttentionSummaryController {
    private final AppAttentionSummaryService service;

    @Operation(summary = "查询 App 提醒汇总",
        description = "返回当前用户的站内未读消息数和各类业务待处理数；未读与待处理是相互独立的统计口径。")
    @GetMapping
    public AjaxResult summary() {
        return AjaxResult.success(service.getSummary(getRequiredDistUserId()));
    }
}
