package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.AppSmsCodeSendDTO;
import com.ruoyi.backend.entity.dto.AppUserAvatarUpdateDTO;
import com.ruoyi.backend.entity.dto.AppUserIdentityBindDTO;
import com.ruoyi.backend.entity.dto.AppUserPhoneUpdateDTO;
import com.ruoyi.backend.entity.dto.AppUserReminderSettingUpdateDTO;
import com.ruoyi.backend.entity.vo.AppMineVO;
import com.ruoyi.backend.entity.vo.AppUserProfileVO;
import com.ruoyi.backend.entity.vo.AppUserReminderSettingVO;
import com.ruoyi.backend.service.AppMineService;
import com.ruoyi.backend.service.AppUserProfileService;
import com.ruoyi.backend.service.IAppAuthService;
import com.ruoyi.backend.service.IDistUserReminderSettingService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.backend.service.AppPromotionService;
import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;

@Tag(name = "AppUser", description = "App 用户中心接口")
@RestController
@RequestMapping("/app/user")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class AppUserController {

    private final IDistUserService distUserService;
    private final AppMineService appMineService;
    private final AppUserProfileService appUserProfileService;
    private final IAppAuthService appAuthService;
    private final IDistUserReminderSettingService distUserReminderSettingService;
    private final AppPromotionService appPromotionService;

    @Operation(summary = "扫码绑定推广人")
    @PostMapping("/bind-promoter")
    @Transactional(rollbackFor = Exception.class)
    public AjaxResult bindPromoter(@RequestParam(required = false) String promotionCode,
                                   @RequestParam(required = false) String token) {
        Long distUserId = getRequiredDistUserId();
        if (distUserId == null) {
            return AjaxResult.error("推广人不存在");
        }
        // 渠道入口优先解析为冻结时的推广码，防止客户端伪造推广码把扫码归属绑定到其他人。
        String resolvedPromotionCode = token == null || token.trim().isEmpty()
            ? promotionCode : appPromotionService.resolvePromotionCode(token);
        if (resolvedPromotionCode == null || resolvedPromotionCode.trim().isEmpty()) {
            return AjaxResult.error("推广码不能为空");
        }
        distUserService.bindPromoter(distUserId, resolvedPromotionCode);
        // 绑定成功后才写入渠道转化事件，失败或已绑定的请求不能制造虚假的渠道转化量。
        appPromotionService.recordBind(token, distUserId);
        return AjaxResult.success();
    }

    @Operation(summary = "查询我的页面聚合数据", description = "查询 App 我的页面所需的用户卡片、订单跟踪、提醒和推广进度。")
    @GetMapping("/mine")
    public AjaxResult getMine() {
        Long distUserId = getRequiredDistUserId();
        AppMineVO mineInfo = appMineService.getMineInfo(distUserId);
        if (mineInfo == null) {
            return AjaxResult.error("用户不存在");
        }
        return AjaxResult.success(mineInfo);
    }

    @Operation(summary = "查询当前用户信息", description = "根据 App-Authorization 解析当前用户，并返回用户基础信息。")
    @GetMapping("/info")
    public AjaxResult getInfo() {
        DistUser user = getCurrentUser();
        if (user == null) {
            return AjaxResult.error("用户不存在");
        }
        appUserProfileService.normalizeStoredAvatarObjectKey(user);
        return AjaxResult.success(user);
    }

    @Operation(summary = "查询当前用户个人档案", description = "返回姓名、身份证等敏感字段的脱敏展示值，以及是否需要完成身份证绑定。")
    @GetMapping("/profile")
    public AjaxResult getProfile() {
        AppUserProfileVO profile = appUserProfileService.getProfile(getRequiredDistUserId());
        return AjaxResult.success(profile);
    }

    @Operation(summary = "绑定当前用户身份证", description = "校验姓名和18位居民身份证后绑定到当前 App 用户，成功后返回更新后的脱敏个人档案。")
    @PutMapping("/profile/identity")
    public AjaxResult bindIdentity(@Valid @RequestBody AppUserIdentityBindDTO dto) {
        AppUserProfileVO profile = appUserProfileService.bindIdentity(getRequiredDistUserId(), dto);
        return AjaxResult.success(profile);
    }

    @Operation(summary = "修改当前用户头像", description = "业务员、门店及其他 App 账号均使用当前 App-Authorization 对应的用户更新头像。头像文件需先上传至公开 avatar 目录，本接口仅接收上传结果中的 objectKey，数据库不保存访问地址。")
    @PutMapping("/avatar")
    public AjaxResult updateAvatar(@Valid @RequestBody AppUserAvatarUpdateDTO dto) {
        String avatar = appUserProfileService.updateAvatar(getRequiredDistUserId(), dto);
        AjaxResult result = AjaxResult.success();
        result.put("objectKey", avatar);
        return result;
    }

    @Operation(summary = "查询当前用户分享信息", description = "根据 App-Authorization 解析当前用户，并返回分享页面所需的用户 ID、昵称和头像。")
    @GetMapping("/share-info")
    public AjaxResult getShareInfo() {
        DistUser user = getCurrentUser();
        if (user == null) {
            return AjaxResult.error("用户不存在");
        }
        appUserProfileService.normalizeStoredAvatarObjectKey(user);
        AjaxResult result = AjaxResult.success();
        result.put("userId", user.getId());
        result.put("username", user.getUsername());
        result.put("avatar", user.getAvatar());
        return result;
    }

    @Operation(summary = "修改当前用户手机号", description = "根据 App-Authorization 解析当前用户，并通过短信验证码或号码认证完成手机号改绑。")
    @PutMapping("/phone")
    public AjaxResult updatePhone(@Valid @RequestBody AppUserPhoneUpdateDTO dto) {
        DistUser user = getCurrentUser();
        if (user == null) {
            return AjaxResult.error("用户不存在");
        }
        appAuthService.updatePhone(user.getId(), dto);
        return AjaxResult.success();
    }

    @Operation(summary = "发送改绑手机号短信认证验证码", description = "向新的手机号发送阿里云短信认证服务验证码，用于改绑手机号校验。")
    @PostMapping("/phone/sms-code/send")
    public AjaxResult sendUpdatePhoneSmsCode(@Valid @RequestBody AppSmsCodeSendDTO dto) {
        // 改绑验证码只能由已登录用户申请，避免匿名请求滥用短信额度向任意号码发送验证码。
        getRequiredDistUserId();
        appAuthService.sendUpdatePhoneSmsCode(dto.getPhone());
        return AjaxResult.success();
    }

    @Operation(summary = "查询当前用户提醒设置", description = "返回提醒设置页面所需的全部开关、阈值和微信订阅授权状态。")
    @GetMapping("/reminder-setting")
    public AjaxResult getReminderSetting() {
        DistUser user = getCurrentUser();
        if (user == null) {
            return AjaxResult.error("用户不存在");
        }
        AppUserReminderSettingVO vo = distUserReminderSettingService.getReminderSetting(user.getId());
        return AjaxResult.success(vo);
    }

    @Operation(summary = "保存当前用户提醒设置", description = "保存提醒设置页面的开关、阈值和微信订阅授权状态。")
    @PutMapping("/reminder-setting")
    public AjaxResult updateReminderSetting(@Valid @RequestBody AppUserReminderSettingUpdateDTO dto) {
        DistUser user = getCurrentUser();
        if (user == null) {
            return AjaxResult.error("用户不存在");
        }
        AppUserReminderSettingVO vo = distUserReminderSettingService.saveReminderSetting(user.getId(), dto);
        return AjaxResult.success(vo);
    }

    private DistUser getCurrentUser() {
        return distUserService.getById(getRequiredDistUserId());
    }
}
