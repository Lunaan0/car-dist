package com.ruoyi.backend.controller.app.store;

import com.ruoyi.backend.service.StoreNotificationService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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

/** 门店端 App 通知中心接口。 */
@Tag(name = "门店端通知", description = "店长查看和管理 App 端消息通知")
@RestController
@RequestMapping("/app/store")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class AppStoreNotifyController {

    private final StoreNotificationService storeNotificationService;

    @Operation(summary = "分页查询门店通知",
        description = "按当前店长身份分页返回消息通知原始标题、内容、场景、时间和已读状态，支持按分类（system/finance/work/equity）和已读状态（all/unread/read）筛选。")
    @GetMapping("/notifications")
    public AjaxResult listNotifications(
        @Parameter(description = "页码，默认1") @RequestParam(defaultValue = "1") Integer pageNum,
        @Parameter(description = "每页条数，默认20") @RequestParam(defaultValue = "20") Integer pageSize,
        @Parameter(description = "通知分类：system-系统, finance-财务, work-工作, equity-权益，不传或all表示全部")
        @RequestParam(required = false) String category,
        @Parameter(description = "已读状态：all-全部, unread-未读, read-已读，不传或all表示全部")
        @RequestParam(required = false) String readStatus) {
        return AjaxResult.success(storeNotificationService.listNotifications(
            getRequiredDistUserId(), null, pageNum, pageSize, category, readStatus));
    }

    @Operation(summary = "标记门店通知已读", description = "仅将属于当前店长的指定通知标记为已读。")
    @PutMapping("/notifications/{id}/read")
    public AjaxResult markNotificationRead(@PathVariable Long id) {
        storeNotificationService.markRead(getRequiredDistUserId(), null, id);
        return AjaxResult.success();
    }

    @Operation(summary = "全部标记门店通知已读", description = "将当前店长可见的全部 App 通知标记为已读。")
    @PutMapping("/notifications/read-all")
    public AjaxResult markAllNotificationsRead() {
        storeNotificationService.markAllRead(getRequiredDistUserId(), null);
        return AjaxResult.success();
    }
}
