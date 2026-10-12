package com.ruoyi.server.controller.app;

import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.AppLoginUser;
import com.ruoyi.server.entity.dto.AppSmsCodeSendDTO;
import com.ruoyi.server.entity.dto.AppUserAvatarUpdateDTO;
import com.ruoyi.server.entity.dto.AppUserIdentityBindDTO;
import com.ruoyi.server.entity.dto.AppUserPasswordUpdateDTO;
import com.ruoyi.server.entity.dto.AppUserPhoneUpdateDTO;
import com.ruoyi.server.entity.dto.AppUserNicknameUpdateDTO;
import com.ruoyi.server.entity.dto.AppFeedbackCreateDTO;
import com.ruoyi.server.entity.dto.AppUserReminderSettingUpdateDTO;
import com.ruoyi.server.entity.dto.AppWechatSubscribeAuthDTO;
import com.ruoyi.server.entity.vo.AppMineVO;
import com.ruoyi.server.entity.vo.AppUserProfileVO;
import com.ruoyi.server.entity.vo.AppUserReminderSettingVO;
import com.ruoyi.server.entity.vo.AppVehicleReminderVO;
import com.ruoyi.server.service.AppMineService;
import com.ruoyi.server.service.AppAvatarService;
import com.ruoyi.server.service.AppUserProfileService;
import com.ruoyi.server.service.IAppAuthService;
import com.ruoyi.server.service.IDistUserReminderSettingService;
import com.ruoyi.server.service.IDistUserService;
import com.ruoyi.server.service.AppPromotionService;
import com.ruoyi.server.service.AppOperationsService;
import static com.ruoyi.server.utils.AppSecurityUtils.getAppLoginUser;
import static com.ruoyi.server.utils.AppSecurityUtils.getRequiredDistUserId;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.enums.OperatorType;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.config.WeChatProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Tag(name = "AppUser", description = "App 用户中心接口")
@RestController
@RequestMapping("/app/user")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class AppUserController {

    private final IDistUserService distUserService;
    private final AppMineService appMineService;
    private final AppUserProfileService appUserProfileService;
    private final AppAvatarService appAvatarService;
    private final IAppAuthService appAuthService;
    private final IDistUserReminderSettingService distUserReminderSettingService;
    private final AppPromotionService appPromotionService;
    private final AppOperationsService appOperationsService;
    private final WeChatProperties weChatProperties;

    @Operation(summary = "扫码绑定推广人", description = "校验推广码及可选渠道 token，并将当前 App 用户与推广人永久绑定。")
    @Log(title = "App扫码绑定推广关系", businessType = BusinessType.UPDATE,
        operatorType = OperatorType.MOBILE, excludeParamNames = {"token"})
    @PostMapping("/bind-promoter")
    public AjaxResult bindPromoter(@RequestParam(required = false) String promotionCode,
                                   @RequestParam(required = false) String token) {
        appPromotionService.bindPromoter(getRequiredDistUserId(), promotionCode, token);
        return AjaxResult.success();
    }

    @Operation(summary = "查询推广绑定状态", description = "扫码识别推广码后，仅返回当前 App 用户是否已有推荐归属，不返回推荐人资料。")
    @GetMapping("/promotion/binding-status")
    public AjaxResult getPromotionBindingStatus() {
        DistUser user = distUserService.getById(getRequiredDistUserId());
        if (user == null) {
            return AjaxResult.error("用户不存在");
        }
        return AjaxResult.success(Collections.singletonMap("bound", user.getReferrerId() != null));
    }

    @Operation(summary = "记录推广入口访问", description = "已登录用户从带渠道 token 的推广链接进入应用时记录一次访问；同一用户同一入口当天重复进入由服务端去重。")
    @PostMapping("/promotion/visit")
    public AjaxResult recordPromotionVisit(@RequestParam String token) {
        // 推广归属始终由服务端通过入口 token 解析，客户端只上报实际进入的入口，不能伪造推广人身份。
        appPromotionService.recordVisit(token, getRequiredDistUserId());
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
        // 个人资料模型已统一完成字段白名单与敏感信息脱敏，App 接口不得直接序列化数据库实体。
        AppUserProfileVO profile = appUserProfileService.getProfile(getRequiredDistUserId());
        AppLoginUser loginUser = getAppLoginUser();
        // 上次登录时间属于当前 token 的会话语义，不能从已更新为“本次登录”的 dist_user 字段直接返回。
        profile.setLastLoginTime(loginUser == null ? null : loginUser.getPreviousLoginTime());
        return AjaxResult.success(profile);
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

    @Operation(summary = "修改当前用户显示姓名", description = "仅修改 App 展示昵称，不修改实名资料和手机号登录账号。")
    @PutMapping("/profile/nickname")
    public AjaxResult updateNickname(@Valid @RequestBody AppUserNicknameUpdateDTO dto) {
        return AjaxResult.success(appUserProfileService.updateNickname(getRequiredDistUserId(), dto));
    }

    @Operation(summary = "提交意见反馈")
    @PostMapping("/feedback")
    public AjaxResult createFeedback(@Valid @RequestBody AppFeedbackCreateDTO dto) {
        return AjaxResult.success(appOperationsService.createFeedback(getRequiredDistUserId(), dto));
    }

    @Operation(summary = "修改当前用户头像", description = "业务员、门店及其他 App 账号均使用当前 App-Authorization 对应的用户更新头像。头像文件需先上传至公开 avatar 目录，本接口仅接收上传结果中的 objectKey，数据库不保存访问地址。")
    @PutMapping("/avatar")
    public AjaxResult updateAvatar(@Valid @RequestBody AppUserAvatarUpdateDTO dto) {
        String avatar = appAvatarService.updateAvatar(getRequiredDistUserId(), dto.getObjectKey());
        AjaxResult result = AjaxResult.success();
        result.put("objectKey", avatar);
        return result;
    }

    @Operation(summary = "修改当前用户登录密码", description = "校验当前登录用户的旧密码后更新 App 登录密码，新密码长度为6到20位。")
    @PutMapping("/password")
    public AjaxResult updatePassword(@Valid @RequestBody AppUserPasswordUpdateDTO dto) {
        appUserProfileService.updatePassword(getRequiredDistUserId(), dto);
        return AjaxResult.success();
    }

    @Operation(summary = "查询当前用户分享信息", description = "根据 App-Authorization 解析当前用户，并返回分享页面所需的用户 ID、昵称和头像。")
    @GetMapping("/share-info")
    public AjaxResult getShareInfo() {
        DistUser user = getCurrentUser();
        if (user == null) {
            return AjaxResult.error("用户不存在");
        }
        appAvatarService.normalizeStoredAvatarObjectKey(user);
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

    @Operation(summary = "发送改绑手机号短信验证码", description = "通过阿里云短信服务向新的手机号发送验证码，用于改绑手机号校验。")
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

    @Operation(summary = "查询当前车辆提醒数据", description = "按当前用户最后一笔已完成汽车订单返回付款方式、下期还款、保养里程和保险到期原始数据。")
    @GetMapping("/vehicle-reminder")
    public AjaxResult getVehicleReminder() {
        AppVehicleReminderVO reminder = appMineService.getVehicleReminder(getRequiredDistUserId());
        return AjaxResult.success(reminder);
    }

    @GetMapping("/wechat-subscribe/config")
    public AjaxResult getWechatSubscribeConfig() {
        getRequiredDistUserId();
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("mode", weChatProperties.isMockSubscribeMode() ? "mock" : "wechat");
        config.put("templateIds", weChatProperties.isMockSubscribeMode()
                ? Collections.emptyList()
                : weChatProperties.getConfiguredTemplateScenes().stream()
                    .map(weChatProperties::getTemplateId)
                    .limit(3)
                    .toList());
        return AjaxResult.success(config);
    }

    @PostMapping("/wechat-subscribe/auth")
    public AjaxResult reportWechatSubscribeAuthorization(@Valid @RequestBody AppWechatSubscribeAuthDTO dto) {
        Long userId = getRequiredDistUserId();
        List<String> requestedTemplateIds = dto.getTemplateIds() == null ? Collections.emptyList() : dto.getTemplateIds();
        if (weChatProperties.isMockSubscribeMode()) {
            return AjaxResult.success(distUserReminderSettingService.recordWechatSubscribeAuthorization(userId,
                    Collections.emptyList(), "mock"));
        }
        Set<String> configuredTemplateIds = weChatProperties.getConfiguredTemplateScenes().stream()
                .map(weChatProperties::getTemplateId)
                .collect(java.util.stream.Collectors.toSet());
        if (configuredTemplateIds.isEmpty()) {
            throw new ServiceException("Wechat subscription templates are not configured");
        }
        if (requestedTemplateIds.stream().anyMatch(templateId -> StringUtils.isEmpty(templateId) || !configuredTemplateIds.contains(templateId))) {
            throw new ServiceException("Requested template must be configured");
        }
        List<String> acceptedTemplateIds = requestedTemplateIds.stream()
                .filter(templateId -> "accept".equals(dto.getAuthResults() == null ? null : dto.getAuthResults().get(templateId)))
                .toList();
        if (acceptedTemplateIds.isEmpty()) {
            return AjaxResult.success(distUserReminderSettingService.getReminderSetting(userId));
        }
        return AjaxResult.success(distUserReminderSettingService.recordWechatSubscribeAuthorization(userId,
                acceptedTemplateIds, "wechat"));
    }

    private DistUser getCurrentUser() {
        return distUserService.getById(getRequiredDistUserId());
    }
}
