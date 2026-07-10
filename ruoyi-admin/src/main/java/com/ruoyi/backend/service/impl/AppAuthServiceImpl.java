package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.config.AppAuthSmsCodeProperties;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.AppLoginDTO;
import com.ruoyi.backend.entity.dto.AppLoginUser;
import com.ruoyi.backend.entity.dto.AppRegisterDTO;
import com.ruoyi.backend.entity.dto.AppUserPhoneUpdateDTO;
import com.ruoyi.backend.entity.vo.AppLoginVo;
import com.ruoyi.backend.enums.DistUserLevel;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.service.AppTokenService;
import com.ruoyi.backend.service.IAppAuthService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.core.domain.entity.SysUser;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.enums.UserStatus;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.service.impl.AliyunPhoneAuthService;
import com.ruoyi.extend.service.impl.AliyunSmsAuthService;
import com.ruoyi.extend.service.impl.WeChatService;
import com.ruoyi.system.service.ISysUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class AppAuthServiceImpl implements IAppAuthService {

    private static final String CODE_PREFIX = "LC";
    private static final int PROMOTION_CODE_LENGTH = 6;
    private static final String SCENE_REGISTER = "app_register";
    private static final String SCENE_UPDATE_PHONE = "app_update_phone";
    private static final Pattern PHONE_PATTERN = Pattern.compile("^1\\d{10}$");

    private final WeChatService weChatService;
    private final IDistUserService distUserService;
    private final ISysUserService sysUserService;
    private final AppTokenService appTokenService;
    private final RedisCache redisCache;
    private final AliyunPhoneAuthService aliyunPhoneAuthService;
    private final AliyunSmsAuthService aliyunSmsAuthService;
    private final AppAuthSmsCodeProperties smsCodeProperties;

    /**
     * App 统一登录入口。
     * 有微信 code 时走微信 openid 登录；没有 code 时走账号密码登录，账号密码只用于后台账号校验，
     * 最终仍转换为 dist_user 的 App 登录态，保证 App 后续接口统一通过 AppUserContext 获取分销用户。
     */
    @Override
    public AppLoginVo login(AppLoginDTO dto) {
        if (dto == null) {
            throw new ServiceException("登录参数不能为空");
        }
        if (StringUtils.isNotEmpty(dto.getCode())) {
            return loginByWechat(dto.getCode());
        }
        return loginByPassword(dto);
    }

    private AppLoginVo loginByWechat(String code) {
        WeChatService.WeChatSession session = weChatService.code2session(code);
        String openid = session.getOpenid();

        DistUser distUser = distUserService.getOne(
            new LambdaQueryWrapper<DistUser>().eq(DistUser::getOpenid, openid));

        AppLoginVo vo = new AppLoginVo();
        if (distUser == null) {
            vo.setNeedRegister(true);
            vo.setOpenid(openid);
            return vo;
        }

        ensureDistUserEnabled(distUser);
        return buildLoginVo(distUser);
    }

    private AppLoginVo loginByPassword(AppLoginDTO dto) {
        String account = normalizeRequiredText(dto.getUsername(), "账号不能为空");
        String password = normalizeRequiredText(dto.getPassword(), "密码不能为空");

        DistUser matchedDistUser = findDistUserByAccount(account);
        SysUser sysUser = findSysUserForAppLogin(account, matchedDistUser);
        ensureSysUserCanLogin(sysUser);
        if (!SecurityUtils.matchesPassword(password, sysUser.getPassword())) {
            throw new ServiceException("账号或密码错误");
        }

        DistUser distUser = matchedDistUser;
        if (distUser == null || distUser.getSysUserId() == null || !sysUser.getUserId().equals(distUser.getSysUserId())) {
            distUser = distUserService.getOne(
                new LambdaQueryWrapper<DistUser>().eq(DistUser::getSysUserId, sysUser.getUserId()), false);
        }
        if (distUser == null && StringUtils.isNotEmpty(sysUser.getPhonenumber())) {
            distUser = distUserService.getOne(
                new LambdaQueryWrapper<DistUser>().eq(DistUser::getPhone, sysUser.getPhonenumber()), false);
        }
        if (distUser == null) {
            throw new ServiceException("当前账号未绑定App分销用户");
        }

        ensureDistUserEnabled(distUser);
        return buildLoginVo(distUser);
    }

    private SysUser findSysUserForAppLogin(String account, DistUser matchedDistUser) {
        SysUser sysUser = sysUserService.selectUserByUserName(account);
        if (sysUser != null) {
            return sysUser;
        }
        if (matchedDistUser != null && matchedDistUser.getSysUserId() != null) {
            return sysUserService.selectUserById(matchedDistUser.getSysUserId());
        }

        SysUser query = new SysUser();
        query.setPhonenumber(account);
        List<SysUser> users = sysUserService.selectUserList(query);
        return users == null || users.isEmpty() ? null : users.get(0);
    }

    private DistUser findDistUserByAccount(String account) {
        LambdaQueryWrapper<DistUser> queryWrapper = new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getPhone, account)
            .or()
            .eq(DistUser::getUsername, account);
        return distUserService.getOne(queryWrapper, false);
    }

    private void ensureSysUserCanLogin(SysUser sysUser) {
        if (sysUser == null) {
            throw new ServiceException("账号或密码错误");
        }
        if (UserStatus.DELETED.getCode().equals(sysUser.getDelFlag())) {
            throw new ServiceException("账号已被删除");
        }
        if (UserStatus.DISABLE.getCode().equals(sysUser.getStatus())) {
            throw new ServiceException("账号已被停用");
        }
    }

    private void ensureDistUserEnabled(DistUser distUser) {
        if (distUser == null) {
            throw new ServiceException("App用户不存在");
        }
        if (Boolean.TRUE.equals(distUser.getStatus())) {
            throw new ServiceException("账号已被停用");
        }
    }

    private AppLoginVo buildLoginVo(DistUser distUser) {
        AppLoginUser loginUser = new AppLoginUser();
        loginUser.setDistUserId(distUser.getId());
        loginUser.setDistUser(distUser);

        AppLoginVo vo = new AppLoginVo();
        vo.setToken(appTokenService.createToken(loginUser));
        vo.setNeedRegister(false);
        vo.setDistUser(distUser);
        return vo;
    }

    private String normalizeRequiredText(String value, String message) {
        if (StringUtils.isEmpty(value)) {
            throw new ServiceException(message);
        }
        String normalizedValue = value.trim();
        if (StringUtils.isEmpty(normalizedValue)) {
            throw new ServiceException(message);
        }
        return normalizedValue;
    }

    /**
     * 微信新用户注册。
     * 手机号可以通过短信认证服务验证码核验，也可以通过号码认证 accessToken 直接取号；
     * 两种方式最终都归一成 verifiedPhone，后续创建 dist_user 时只使用已验真的手机号。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppLoginVo register(AppRegisterDTO dto) {
        String verifiedPhone = resolveVerifiedPhone(
            SCENE_REGISTER,
            dto.getPhone(),
            dto.getSmsCode(),
            dto.getPhoneAuthAccessToken());
        ensurePhoneAvailable(verifiedPhone, null, "该手机号已被注册");

        long count = distUserService.count(
            new LambdaQueryWrapper<DistUser>().eq(DistUser::getOpenid, dto.getOpenid()));
        if (count > 0) {
            throw new ServiceException("该微信已绑定其他账号");
        }

        DistUser distUser = new DistUser();
        distUser.setOpenid(dto.getOpenid());
        distUser.setPhone(verifiedPhone);
        distUser.setUsername(dto.getUsername() != null
            ? dto.getUsername()
            : ("用户" + verifiedPhone.substring(Math.max(0, verifiedPhone.length() - 4))));
        distUser.setAvatar(dto.getAvatar());
        distUser.setRoleType(DistUserRoleType.OWNER);
        distUser.setLevel(DistUserLevel.OWNER);
        distUser.setStatus(false);
        distUser.setIsStoreEmployee(false);

        if (dto.getReferrerId() != null) {
            DistUser referrer = distUserService.getById(dto.getReferrerId());
            if (referrer != null) {
                distUser.setReferrerId(dto.getReferrerId());
                distUser.setParentId(dto.getReferrerId());
            }
        }

        saveWithRetry(distUser);
        return buildLoginVo(distUser);
    }

    @Override
    public void sendRegisterSmsCode(String phoneNumber) {
        sendSmsCode(SCENE_REGISTER, phoneNumber);
    }

    @Override
    public void sendUpdatePhoneSmsCode(String phoneNumber) {
        sendSmsCode(SCENE_UPDATE_PHONE, phoneNumber);
    }

    /**
     * 按业务场景发送短信认证验证码。
     * 这里接入的是阿里云号码认证产品下的短信认证能力：后端只提交手机号、签名、模板和 ##code## 占位符，
     * 验证码由阿里云生成并负责后续核验；本地 Redis 只保留发送标记和重发锁，不保存明文验证码。
     */
    private void sendSmsCode(String sceneCode, String phoneNumber) {
        ensureSmsEnabled();
        String normalizedSceneCode = normalizeSceneCode(sceneCode);
        String normalizedPhone = normalizeRequiredPhone(phoneNumber);

        String lockKey = buildLockKey(normalizedSceneCode, normalizedPhone);
        if (Boolean.TRUE.equals(redisCache.hasKey(lockKey))) {
            throw new ServiceException("短信发送过于频繁，请稍后再试");
        }

        if (isTestMode()) {
            redisCache.setCacheObject(buildCodeKey(normalizedSceneCode, normalizedPhone), resolveTestCode(), safeTtlSeconds(), TimeUnit.SECONDS);
            redisCache.setCacheObject(lockKey, "1", safeResendIntervalSeconds(), TimeUnit.SECONDS);
            return;
        }

        aliyunSmsAuthService.sendVerifyCode(
            normalizedSceneCode,
            normalizedPhone,
            safeTtlSeconds(),
            safeResendIntervalSeconds(),
            safeCodeLength(),
            resolveTemplateParamName()
        );
        redisCache.setCacheObject(buildCodeKey(normalizedSceneCode, normalizedPhone), "SENT", safeTtlSeconds(), TimeUnit.SECONDS);
        redisCache.setCacheObject(lockKey, "1", safeResendIntervalSeconds(), TimeUnit.SECONDS);
    }

    /**
     * 通过阿里云号码认证 accessToken 取号。
     */
    @Override
    public String resolvePhoneByAccessToken(String accessToken) {
        String resolvedPhone = normalizeOptionalPhone(aliyunPhoneAuthService.getMobileByToken(accessToken));
        if (StringUtils.isEmpty(resolvedPhone)) {
            throw new ServiceException("号码认证未返回有效手机号");
        }
        return resolvedPhone;
    }

    @Override
    public void updatePhone(Long distUserId, AppUserPhoneUpdateDTO dto) {
        if (distUserId == null) {
            throw new ServiceException("用户不存在");
        }
        DistUser user = distUserService.getById(distUserId);
        if (user == null) {
            throw new ServiceException("用户不存在");
        }
        String phone = resolveVerifiedPhone(
            SCENE_UPDATE_PHONE,
            dto.getPhone(),
            dto.getSmsCode(),
            dto.getPhoneAuthAccessToken()
        );
        ensurePhoneAvailable(phone, distUserId, "该手机号已被其他用户绑定");
        user.setPhone(phone);
        distUserService.updateById(user);
    }

    /**
     * 校验短信认证验证码。
     * 测试模式仍使用本地固定验证码，便于联调；正式模式调用阿里云 CheckSmsVerifyCode，
     * 让云端完成验证码是否正确、是否过期、是否属于当前手机号和认证方案的判断。
     */
    private void verifySmsCode(String sceneCode, String phoneNumber, String smsCode) {
        ensureSmsEnabled();
        String normalizedSceneCode = normalizeSceneCode(sceneCode);
        String normalizedPhone = normalizeRequiredPhone(phoneNumber);
        if (StringUtils.isEmpty(smsCode)) {
            throw new ServiceException("短信验证码不能为空");
        }

        String cacheKey = buildCodeKey(normalizedSceneCode, normalizedPhone);
        String sendMarker = redisCache.getCacheObject(cacheKey);
        if (StringUtils.isEmpty(sendMarker)) {
            throw new ServiceException("短信验证码已过期，请重新获取");
        }

        if (isTestMode()) {
            if (!StringUtils.equals(resolveTestCode(), smsCode.trim())) {
                throw new ServiceException("短信验证码不正确");
            }
            redisCache.deleteObject(cacheKey);
            return;
        }

        if (!aliyunSmsAuthService.checkVerifyCode(normalizedSceneCode, normalizedPhone, smsCode)) {
            throw new ServiceException("短信验证码不正确");
        }
        redisCache.deleteObject(cacheKey);
    }

    /**
     * 优先使用号码认证取号；没有 accessToken 时退回短信认证验证码核验。
     */
    private String resolveVerifiedPhone(String sceneCode, String phoneNumber, String smsCode, String phoneAuthAccessToken) {
        if (StringUtils.isNotEmpty(phoneAuthAccessToken)) {
            String resolvedPhone = resolvePhoneByAccessToken(phoneAuthAccessToken);
            String normalizedInputPhone = normalizeOptionalPhone(phoneNumber);
            if (StringUtils.isNotEmpty(normalizedInputPhone) && !StringUtils.equals(normalizedInputPhone, resolvedPhone)) {
                throw new ServiceException("号码认证返回的手机号与提交手机号不一致");
            }
            return resolvedPhone;
        }
        String normalizedPhone = normalizeRequiredPhone(phoneNumber);
        if (StringUtils.isEmpty(smsCode)) {
            throw new ServiceException("请先完成短信认证验证码校验或号码认证");
        }
        verifySmsCode(sceneCode, normalizedPhone, smsCode);
        return normalizedPhone;
    }

    /**
     * 检查手机号唯一性。换绑场景允许排除当前用户自己，避免把原号码误判成冲突。
     */
    private void ensurePhoneAvailable(String phoneNumber, Long excludeUserId, String occupiedMessage) {
        String normalizedPhone = normalizeRequiredPhone(phoneNumber);
        LambdaQueryWrapper<DistUser> queryWrapper = new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getPhone, normalizedPhone);
        if (excludeUserId != null) {
            queryWrapper.ne(DistUser::getId, excludeUserId);
        }
        if (distUserService.count(queryWrapper) > 0) {
            throw new ServiceException(StringUtils.isEmpty(occupiedMessage) ? "该手机号已被占用" : occupiedMessage);
        }
    }

    /**
     * 推广码对外可见且要求唯一，因此在并发冲突时做有限次重试。
     */
    private void saveWithRetry(DistUser distUser) {
        boolean saved = false;
        for (int i = 0; i < 3; i++) {
            distUser.setPromotionCode(generatePromotionCode());
            try {
                saved = distUserService.save(distUser);
                if (saved) {
                    return;
                }
            } catch (DuplicateKeyException e) {
                log.warn("推广码冲突，第{}次重试", i + 1);
                if (i == 2) {
                    throw new ServiceException("注册失败，请重试");
                }
            }
        }
        if (!saved) {
            throw new ServiceException("注册失败");
        }
    }

    /**
     * 生成推广码，并在数据库中再次检查是否重复，确保返回前仍然唯一。
     */
    public String generatePromotionCode() {
        String code;
        int retryCount = 0;
        do {
            code = CODE_PREFIX + generateRandomCode();
            retryCount++;
            if (retryCount > 10) {
                throw new ServiceException("生成推广码失败，请重试");
            }
        } while (distUserService.countByPromotionCode(code));
        return code;
    }

    private String generateRandomCode() {
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        StringBuilder sb = new StringBuilder();
        Random random = new Random();
        for (int i = 0; i < PROMOTION_CODE_LENGTH; i++) {
            int index = random.nextInt(chars.length());
            sb.append(chars.charAt(index));
        }
        return sb.toString();
    }

    private void ensureSmsEnabled() {
        if (!Boolean.TRUE.equals(smsCodeProperties.getEnabled()) && !isTestMode()) {
            throw new ServiceException("短信验证码功能未开启");
        }
    }

    private boolean isTestMode() {
        return Boolean.TRUE.equals(smsCodeProperties.getTestModeEnabled());
    }

    private String resolveTestCode() {
        return StringUtils.isEmpty(smsCodeProperties.getTestCode()) ? "123456" : smsCodeProperties.getTestCode().trim();
    }

    private String normalizeSceneCode(String sceneCode) {
        if (StringUtils.isEmpty(sceneCode)) {
            throw new ServiceException("验证码场景不能为空");
        }
        return sceneCode.trim();
    }

    private String normalizeRequiredPhone(String phoneNumber) {
        String normalizedPhone = normalizeOptionalPhone(phoneNumber);
        if (StringUtils.isEmpty(normalizedPhone)) {
            throw new ServiceException("手机号不能为空");
        }
        return normalizedPhone;
    }

    /**
     * 在入口处统一校验手机号格式，后续逻辑默认这里拿到的是合法手机号。
     */
    private String normalizeOptionalPhone(String phoneNumber) {
        if (StringUtils.isEmpty(phoneNumber)) {
            return null;
        }
        String normalizedPhone = phoneNumber.trim();
        if (!PHONE_PATTERN.matcher(normalizedPhone).matches()) {
            throw new ServiceException("手机号格式不正确");
        }
        return normalizedPhone;
    }

    private int safeCodeLength() {
        return smsCodeProperties.getCodeLength() == null || smsCodeProperties.getCodeLength() < 4 ? 6 : smsCodeProperties.getCodeLength();
    }

    private int safeTtlSeconds() {
        return smsCodeProperties.getTtlSeconds() == null || smsCodeProperties.getTtlSeconds() < 60 ? 300 : smsCodeProperties.getTtlSeconds();
    }

    private int safeResendIntervalSeconds() {
        return smsCodeProperties.getResendIntervalSeconds() == null || smsCodeProperties.getResendIntervalSeconds() < 1
            ? 60
            : smsCodeProperties.getResendIntervalSeconds();
    }

    private String resolveTemplateParamName() {
        return StringUtils.isEmpty(smsCodeProperties.getTemplateParamName()) ? "code" : smsCodeProperties.getTemplateParamName().trim();
    }

    private String buildCodeKey(String sceneCode, String phoneNumber) {
        return "app:auth:sms:code:" + sceneCode + ":" + phoneNumber;
    }

    private String buildLockKey(String sceneCode, String phoneNumber) {
        return "app:auth:sms:lock:" + sceneCode + ":" + phoneNumber;
    }
}