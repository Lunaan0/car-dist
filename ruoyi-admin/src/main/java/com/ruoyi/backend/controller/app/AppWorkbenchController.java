package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.context.AppUserContext;
import com.ruoyi.backend.entity.vo.AppWorkbenchVO;
import com.ruoyi.backend.service.AppWorkbenchService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "AppWorkbench", description = "App 业务员工作台接口")
@RestController
@RequestMapping("/app/workbench")
@RequiredArgsConstructor
public class AppWorkbenchController {

    private final AppWorkbenchService appWorkbenchService;

    @Operation(summary = "查询业务员工作台首页", description = "聚合返回业务员端首页需要的今日业务总览、待办提醒、快捷入口和最新动态。")
    @GetMapping("/home")
    public AjaxResult getHome() {
        Long distUserId = AppUserContext.getDistUserId();
        if (distUserId == null) {
            return AjaxResult.error("用户未登录");
        }
        AppWorkbenchVO workbench = appWorkbenchService.getWorkbench(distUserId);
        if (workbench == null) {
            return AjaxResult.error("用户不存在");
        }
        return AjaxResult.success(workbench);
    }
}
