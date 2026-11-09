package com.ruoyi.server.controller.app;

import com.ruoyi.server.entity.dto.*;
import com.ruoyi.server.entity.vo.AppLoginVo;
import com.ruoyi.server.entity.vo.AppRegistrationStoreVO;
import com.ruoyi.server.service.AppTokenService;
import com.ruoyi.server.service.IAppAuthService;
import com.ruoyi.server.service.IDistRegionPromotionApplicationService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.MediaType;

import java.util.List;

@Tag(name = "AppAuth", description = "App 登录、注册和 token 刷新接口")
@RestController
@RequestMapping("/app")
@RequiredArgsConstructor
public class AppAuthController {

    private final IAppAuthService appAuthService;
    private final AppTokenService appTokenService;
    private final IDistRegionPromotionApplicationService regionPromotionService;

    @Operation(summary = "App统一登录", description = "根据 type/loginType 选择微信登录或手机号密码登录。移动 App 微信授权可同步昵称和头像，资料授权失败仍可继续实名绑定；服务端不向客户端返回 access_token 或未脱敏实名。")
    @PostMapping("/login")
    public AjaxResult login(@Valid @RequestBody AppLoginDTO dto) {
        AppLoginVo vo = appAuthService.login(dto);
        return AjaxResult.success(vo);
    }

    @Operation(summary = "App 用户注册", description = "普通手机号注册仅用于提交业务员入驻申请，需选择门店并提交真实姓名和身份证号；车主仅通过微信新用户补资料流程注册，门店及代理账号由后台创建。推荐码由服务端校验，返回资料全部脱敏。")
    @PostMapping("/register")
    public AjaxResult register(@Valid @RequestBody AppRegisterDTO dto, HttpServletRequest request) {
        AppLoginVo vo = appAuthService.register(dto, request);
        return AjaxResult.success(vo);
    }

    @Operation(summary = "选择手机号登录账号", description = "同一手机号同时存在门店和代理账号时，选择本次要进入的账号。")
    @PostMapping("/login/select")
    public AjaxResult selectLogin(@Valid @RequestBody AppLoginSelectDTO dto) {
        return AjaxResult.success(appAuthService.selectLoginAccount(dto));
    }

    @Operation(summary = "发送代理首次设置密码短信", description = "根据一次性设置凭证向代理账号手机号发送设置密码短信。")
    @PostMapping("/agent/password/setup/sms-code/send")
    public AjaxResult sendAgentPasswordSetupSms(@Valid @RequestBody AppAgentPasswordSetupSmsDTO dto) {
        regionPromotionService.sendSetupSms(dto); return AjaxResult.success();
    }

    @Operation(summary = "设置代理首次登录密码", description = "使用一次性凭证为升级创建的代理账号设置 App 登录密码。")
    @PostMapping("/agent/password/setup")
    public AjaxResult setupAgentPassword(@Valid @RequestBody AppAgentPasswordSetupDTO dto) {
        regionPromotionService.setupPassword(dto); return AjaxResult.success();
    }

    @Operation(summary = "查询业务员注册可选门店", description = "仅返回启用门店的 ID、名称和地址，供未登录的业务员注册页选择申请加入的门店。")
    @GetMapping("/register/stores")
    public AjaxResult registrationStores() {
        List<AppRegistrationStoreVO> stores = appAuthService.listSalesmanRegistrationStores();
        return AjaxResult.success(stores);
    }

    @Operation(summary = "发送注册短信验证码", description = "通过阿里云短信服务向注册手机号发送验证码，用于完成注册校验。")
    @PostMapping("/register/sms-code/send")
    public AjaxResult sendRegisterSmsCode(@Valid @RequestBody AppSmsCodeSendDTO dto) {
        appAuthService.sendRegisterSmsCode(dto.getPhone());
        return AjaxResult.success();
    }

    @Operation(summary = "发送忘记密码验证码", description = "向提交的手机号发送密码找回验证码；无可重置账号时也返回相同成功响应，避免通过发送接口枚举账号。")
    @PostMapping("/password/reset/sms-code/send")
    public AjaxResult sendPasswordResetSmsCode(@Valid @RequestBody AppSmsCodeSendDTO dto) {
        appAuthService.sendPasswordResetSmsCode(dto.getPhone());
        return AjaxResult.success("如该手机号存在可找回的账号，验证码将发送至该手机号");
    }

    @Operation(summary = "验证忘记密码验证码", description = "验证短信验证码并返回该手机号可重置的账号候选和短时凭证，不创建登录会话。")
    @PostMapping("/password/reset/verify")
    public AjaxResult verifyPasswordResetSmsCode(@Valid @RequestBody AppPasswordResetVerifyDTO dto) {
        return AjaxResult.success(appAuthService.verifyPasswordResetSmsCode(dto));
    }

    @Operation(summary = "重置 App 登录密码", description = "凭短信验证后签发的一次性凭证，仅重置凭证授权且仍绑定验证手机号的指定账号。")
    @PostMapping("/password/reset")
    public AjaxResult resetPassword(@Valid @RequestBody AppPasswordResetDTO dto) {
        appAuthService.resetPassword(dto);
        return AjaxResult.success();
    }

    @Operation(summary = "发送移动 App 微信绑定短信", description = "用于验证手机号并绑定移动 App 微信身份。")
    @PostMapping("/wechat/mobile/sms-code/send")
    public AjaxResult sendWechatMobileBindSmsCode(@Valid @RequestBody AppSmsCodeSendDTO dto) {
        appAuthService.sendWechatMobileBindSmsCode(dto.getPhone());
        return AjaxResult.success();
    }

    @Operation(summary = "完成移动 App 微信绑定", description = "已有车主验证手机号后直接绑定登录；新手机号返回一次性注册凭证。")
    @PostMapping("/wechat/mobile/complete")
    public AjaxResult completeWechatMobileBind(@Valid @RequestBody AppWechatMobileCompleteDTO dto) {
        return AjaxResult.success(appAuthService.completeWechatMobileBind(dto));
    }

    @Operation(summary = "移动 App 微信车主实名注册", description = "使用已验证的一次性注册凭证创建车主账号；真实姓名和身份证号必填并通过 HTTPS 传输，推荐人推荐码可选且由服务端校验，返回资料全部脱敏。")
    @PostMapping("/wechat/mobile/register")
    public AjaxResult registerWechatMobile(@Valid @RequestBody AppWechatMobileRegisterDTO dto, HttpServletRequest request) {
        return AjaxResult.success(appAuthService.registerWechatMobile(dto, request));
    }

    @PostMapping(value = "/wechat/mobile/id-card/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AjaxResult uploadWechatRegistrationIdCard(@RequestParam("registrationToken") String registrationToken,
                                                       @RequestParam("file") MultipartFile file) {
        return AjaxResult.success(appAuthService.uploadWechatRegistrationIdCard(registrationToken, file));
    }


    @Operation(summary = "号码认证取号", description = "通过阿里云号码认证 accessToken 换取当前设备授权手机号。")
    @PostMapping("/phone-auth/mobile")
    public AjaxResult resolveMobile(@Valid @RequestBody AppPhoneAuthAccessTokenDTO dto) {
        AjaxResult result = AjaxResult.success();
        result.put("phone", appAuthService.resolvePhoneByAccessToken(dto.getAccessToken()));
        return result;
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

    @Operation(summary = "退出 App 登录", description = "删除 App-Authorization 对应的服务端登录令牌；令牌为空或已失效时也按退出成功处理。")
    @PostMapping("/logout")
    public AjaxResult logout(
        @Parameter(description = "App 登录 token，请通过 App-Authorization 请求头传递")
        @RequestHeader(value = "App-Authorization", required = false) String token) {
        appTokenService.removeToken(token);
        return AjaxResult.success();
    }

}
