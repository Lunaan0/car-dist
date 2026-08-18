package com.ruoyi.web.controller.system;

import com.ruoyi.backend.entity.dto.SysBusinessNoticeQueryDTO;
import com.ruoyi.backend.entity.dto.SysBusinessNoticeAssignDTO;
import com.ruoyi.backend.service.SysBusinessNoticeRecipientService;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 与普通系统公告分离的后台业务通知和待办接口。 */
@RestController
@RequestMapping("/system/business-notifications")
@RequiredArgsConstructor
public class SysBusinessNoticeController {
    private final SysBusinessNoticeRecipientService service;

    @GetMapping
    @PreAuthorize("@ss.hasPermi('system:businessNotice:list')")
    public AjaxResult page(SysBusinessNoticeQueryDTO query) {
        return AjaxResult.success(service.page(SecurityUtils.getUserId(), query));
    }

    @GetMapping("/filter-options")
    @PreAuthorize("@ss.hasPermi('system:businessNotice:list')")
    public AjaxResult filterOptions() {
        return AjaxResult.success(service.filterOptions());
    }

    @GetMapping("/unread-count")
    @PreAuthorize("@ss.hasPermi('system:businessNotice:list')")
    public AjaxResult unreadCount() {
        return AjaxResult.success(service.countSummary(SecurityUtils.getUserId()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@ss.hasPermi('system:businessNotice:list')")
    public AjaxResult detail(@PathVariable Long id) {
        return AjaxResult.success(service.detail(SecurityUtils.getUserId(), id));
    }

    @PutMapping("/{id}/read")
    @PreAuthorize("@ss.hasPermi('system:businessNotice:list')")
    public AjaxResult markRead(@PathVariable Long id) {
        service.markRead(SecurityUtils.getUserId(), id);
        return AjaxResult.success();
    }

    @PutMapping("/read-all")
    @PreAuthorize("@ss.hasPermi('system:businessNotice:list')")
    public AjaxResult markAllRead() {
        int affectedCount = service.markAllRead(SecurityUtils.getUserId());
        return AjaxResult.success(Map.of("affectedCount", affectedCount));
    }

    @PutMapping("/{id}/process")
    @PreAuthorize("@ss.hasPermi('system:businessNotice:process')")
    public AjaxResult process(@PathVariable Long id, @RequestParam String status,
                              @RequestBody(required = false) String remark) {
        service.process(SecurityUtils.getUserId(), id, status, remark);
        return AjaxResult.success();
    }

    @GetMapping("/{id}/assignees")
    @PreAuthorize("@ss.hasPermi('system:businessNotice:assign')")
    public AjaxResult assignees(@PathVariable Long id) {
        return AjaxResult.success(service.listAssignees(SecurityUtils.getUserId(), id));
    }

    @PutMapping("/{id}/assign")
    @PreAuthorize("@ss.hasPermi('system:businessNotice:assign')")
    public AjaxResult assign(@PathVariable Long id, @RequestBody SysBusinessNoticeAssignDTO request) {
        service.assign(SecurityUtils.getUserId(), id, request == null ? null : request.getAssigneeUserId(),
            request == null ? null : request.getRemark());
        return AjaxResult.success();
    }
}
