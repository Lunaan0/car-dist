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

/** 技师 App 个人通知中心；消息按当前技师账号隔离，不暴露其他用户收件箱。 */
@Tag(name = "AppTechnicianNotification", description = "技师个人通知中心")
@RestController
@RequestMapping("/app/technician/notifications")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class AppTechnicianNotificationController {
    private final OwnerNotificationService notificationService;

    @Operation(summary = "查询技师通知", description = "分页返回当前技师本人的站内消息及已读状态。")
    @GetMapping
    public AjaxResult list(@RequestParam(defaultValue = "1") Integer pageNum,
                           @RequestParam(defaultValue = "20") Integer pageSize,
                           @RequestParam(required = false) String readStatus) {
        return AjaxResult.success(notificationService.list(getRequiredDistUserId(), pageNum, pageSize, readStatus));
    }

    @Operation(summary = "查询技师通知详情", description = "读取当前技师本人的通知并标记已读。")
    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable Long id) {
        return AjaxResult.success(notificationService.detail(getRequiredDistUserId(), id));
    }

    @Operation(summary = "查询技师未读通知数", description = "返回当前技师可见的未读站内消息数量。")
    @GetMapping("/unread-count")
    public AjaxResult unreadCount() {
        return AjaxResult.success(java.util.Map.of("unreadCount", notificationService.countUnread(getRequiredDistUserId())));
    }

    @Operation(summary = "标记技师通知已读", description = "仅标记属于当前技师的指定通知。")
    @PutMapping("/{id}/read")
    public AjaxResult markRead(@PathVariable Long id) {
        notificationService.markRead(getRequiredDistUserId(), id);
        return AjaxResult.success();
    }

    @Operation(summary = "全部标记为已读", description = "将当前技师可见的全部站内消息标记为已读。")
    @PutMapping("/read-all")
    public AjaxResult markAllRead() {
        notificationService.markAllRead(getRequiredDistUserId());
        return AjaxResult.success();
    }
}
