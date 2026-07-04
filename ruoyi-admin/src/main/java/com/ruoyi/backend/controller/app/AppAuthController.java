package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.dto.AppLoginDTO;
import com.ruoyi.backend.entity.dto.AppRegisterDTO;
import com.ruoyi.backend.entity.dto.AppLoginUser;
import com.ruoyi.backend.entity.vo.AppLoginVo;
import com.ruoyi.backend.service.AppTokenService;
import com.ruoyi.backend.service.IAppAuthService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "AppAuth", description = "App 登录、注册和 token 刷新接口")
@RestController
@RequestMapping("/app")
@RequiredArgsConstructor
public class AppAuthController {

    private final IAppAuthService appAuthService;
    private final AppTokenService appTokenService;

    @Operation(summary = "微信小程序登录", description = "通过微信小程序 code 登录。已注册用户返回 token 和用户信息，新用户返回 openid 并标记需要注册。")
    @PostMapping("/login")
    public AjaxResult login(@Valid @RequestBody AppLoginDTO dto) {
        AppLoginVo vo = appAuthService.login(dto);
        return AjaxResult.success(vo);
    }

    @Operation(summary = "微信小程序注册", description = "新用户使用 openid、手机号、昵称、头像等信息完成注册，注册成功后返回登录信息。")
    @PostMapping("/register")
    public AjaxResult register(@Valid @RequestBody AppRegisterDTO dto) {
        AppLoginVo vo = appAuthService.register(dto);
        return AjaxResult.success(vo);
    }

    @Operation(summary = "刷新 App token", description = "通过 App-Authorization 请求头传入旧 token，刷新其有效期。")
    @PostMapping("/token/refresh")
    public AjaxResult refreshToken(
            @Parameter(description = "App 登录 token，请通过 App-Authorization 请求头传递", required = true)
            @RequestHeader("App-Authorization") String token) {
        AppLoginUser loginUser = appTokenService.getLoginUser(token);
        if (loginUser == null) {
            return AjaxResult.error("token无效或已过期");
        }
        appTokenService.refreshToken(loginUser);
        return AjaxResult.success();
    }
}
