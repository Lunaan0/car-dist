package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.dto.AgentWorkPlanActionDTO;
import com.ruoyi.backend.service.AgentWorkPlanService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;

/** 管理端工作计划查询和单级审批入口；不提供修改、执行和删除能力。 */
@RestController
@RequestMapping("/dist-agent-work-plan")
@RequiredArgsConstructor
public class AgentWorkPlanController {
    private final AgentWorkPlanService service;

    @PreAuthorize("@ss.hasPermi('dist:agentWorkPlan:list')")
    @GetMapping("/list")
    public Result<Page<Map<String, Object>>> list(String agentName, String level, String storeName,
                                                  String type, String status,
                                                  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                                                  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
                                                  @RequestParam(defaultValue = "1") Integer pageNum,
                                                  @RequestParam(defaultValue = "10") Integer pageSize) {
        return Result.success(service.adminPage(agentName, level, storeName, type, status, startDate, endDate, pageNum, pageSize));
    }

    @PreAuthorize("@ss.hasPermi('dist:agentWorkPlan:query')")
    @GetMapping("/{id}") public Result<Map<String, Object>> detail(@PathVariable Long id) { return Result.success(service.adminDetail(id)); }

    @Log(title = "代理工作计划审批通过", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:agentWorkPlan:approve')")
    @PostMapping("/{id}/approve")
    public Result<Void> approve(@PathVariable Long id, @RequestBody AgentWorkPlanActionDTO dto) {
        service.approve(id, dto.getVersion(), dto.getOpinion(), SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return Result.success();
    }

    @Log(title = "代理工作计划驳回", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:agentWorkPlan:approve')")
    @PostMapping("/{id}/reject")
    public Result<Void> reject(@PathVariable Long id, @RequestBody AgentWorkPlanActionDTO dto) {
        service.reject(id, dto.getVersion(), dto.getReason(), SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:agentWorkPlan:query')")
    @GetMapping("/{id}/photo-url")
    public Result<String> photoUrl(@PathVariable Long id, @RequestParam String objectKey) {
        return Result.success(service.adminPhotoUrl(id, objectKey));
    }
}
