package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.dto.AppLoginDTO;
import com.ruoyi.backend.entity.dto.AppRegisterDTO;
import com.ruoyi.backend.entity.model.AppLoginUser;
import com.ruoyi.backend.entity.vo.AppLoginVo;
import com.ruoyi.backend.service.AppTokenService;
import com.ruoyi.backend.service.IAppAuthService;
import com.ruoyi.common.core.domain.AjaxResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/app")
@RequiredArgsConstructor
public class AppAuthController {

    private final IAppAuthService appAuthService;
    private final AppTokenService appTokenService;

    /**
     * 微信小程序登录
     */
    @PostMapping("/login")
    public AjaxResult login(@Valid @RequestBody AppLoginDTO dto) {
        AppLoginVo vo = appAuthService.login(dto);
        return AjaxResult.success(vo);
    }

    /**
     * 微信小程序注册
     */
    @PostMapping("/register")
    public AjaxResult register(@Valid @RequestBody AppRegisterDTO dto) {
        AppLoginVo vo = appAuthService.register(dto);
        return AjaxResult.success(vo);
    }

    /**
     * 刷新token
     */
    @PostMapping("/token/refresh")
    public AjaxResult refreshToken(@RequestHeader("App-Authorization") String token) {
        AppLoginUser loginUser = appTokenService.getLoginUser(token);
        if (loginUser == null) {
            return AjaxResult.error("token无效或已过期");
        }
        appTokenService.refreshToken(loginUser);
        return AjaxResult.success();
    }
}
