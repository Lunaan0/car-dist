package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.service.OwnerNotificationService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** 车主 App 个人通知中心。 */
@Tag(name = "AppOwnerNotification", description = "车主个人通知中心")
@RestController
@RequestMapping("/app/owner/notifications")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class AppOwnerNotificationController {
    private final OwnerNotificationService service;

    @Operation(summary = "查询车主通知", description = "分页返回当前车主本人的站内消息及已读状态。")
    @GetMapping
    public AjaxResult list(@RequestParam(defaultValue = "1") Integer pageNum,
                           @RequestParam(defaultValue = "20") Integer pageSize,
                           @RequestParam(required = false) String readStatus) {
        return AjaxResult.success(service.list(getRequiredDistUserId(), pageNum, pageSize, readStatus));
    }

    @Operation(summary = "查询车主通知详情", description = "读取当前车主本人的通知并标记已读。")
    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable Long id) {
        return AjaxResult.success(service.detail(getRequiredDistUserId(), id));
    }

    @Operation(summary = "查询车主未读通知数", description = "返回当前车主可见通知的未读数量。")
    @GetMapping("/unread-count")
    public AjaxResult unreadCount() {
        return AjaxResult.success(java.util.Map.of("unreadCount", service.countUnread(getRequiredDistUserId())));
    }

    @Operation(summary = "标记车主通知已读", description = "仅标记属于当前车主的指定通知。")
    @PutMapping("/{id}/read")
    public AjaxResult markRead(@PathVariable Long id) {
        service.markRead(getRequiredDistUserId(), id);
        return AjaxResult.success();
    }

    @Operation(summary = "全部标记为已读", description = "将当前车主可见的全部站内通知标记为已读。")
    @PutMapping("/read-all")
    public AjaxResult markAllRead() {
        service.markAllRead(getRequiredDistUserId());
        return AjaxResult.success();
    }
}
