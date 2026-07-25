package com.ruoyi.backend.controller.app.store;

import com.ruoyi.backend.service.AppStoreMineService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/**
 * 门店端个人中心接口。
 */
@Tag(name = "门店端个人中心", description = "店长查看个人信息和门店信息")
@RestController
@RequestMapping("/app/store/mine")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class AppStoreMineController {

    private final AppStoreMineService appStoreMineService;

    @Operation(summary = "查询门店个人中心信息", description = "根据当前店长登录态返回其个人信息和所属门店信息的原始字段，不进行展示文案拼接或格式加工。")
    @GetMapping("/info")
    public AjaxResult info() {
        return AjaxResult.success(appStoreMineService.getStoreMineInfo(getRequiredDistUserId()));
    }
}
