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
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.service.AliyunSmsService;
import com.ruoyi.extend.service.impl.AliyunPhoneAuthService;
import com.ruoyi.extend.service.impl.WeChatService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class AppAuthServiceImpl implements IAppAuthService {

    private static final String CODE_PREFIX = "LC";
    private static final String SCENE_REGISTER = "app_register";
    private static final String SCENE_UPDATE_PHONE = "app_update_phone";
    private static final int CODE_LENGTH = 6;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Pattern PHONE_PATTERN = Pattern.compile("^1\\d{10}$");

    private final WeChatService weChatService;
    private final IDistUserService distUserService;
    private final AppTokenService appTokenService;
    private final RedisCache redisCache;
    private final AliyunSmsService aliyunSmsService;
    private final AliyunPhoneAuthService aliyunPhoneAuthService;
    private final AppAuthSmsCodeProperties smsCodeProperties;

    @Override
    public AppLoginVo login(AppLoginDTO dto) {
        WeChatService.WeChatSession session = weChatService.code2session(dto.getCode());
        String openid = session.getOpenid();

        DistUser distUser = distUserService.getOne(
            new LambdaQueryWrapper<DistUser>().eq(DistUser::getOpenid, openid));

        AppLoginVo vo = new AppLoginVo();
        if (distUser == null) {
            vo.setNeedRegister(true);
            vo.setOpenid(openid);
            return vo;
        }

        if ("1".equals(distUser.getStatus())) {
            throw new ServiceException("账号已被停用");
        }

        AppLoginUser loginUser = new AppLoginUser();
        loginUser.setDistUserId(distUser.getId());
        loginUser.setDistUser(distUser);

        String token = appTokenService.createToken(loginUser);
        vo.setToken(token);
        vo.setNeedRegister(false);
        vo.setDistUser(distUser);
        return vo;
    }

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

        AppLoginUser loginUser = new AppLoginUser();
        loginUser.setDistUserId(distUser.getId());
        loginUser.setDistUser(distUser);

        String token = appTokenService.createToken(loginUser);

        AppLoginVo vo = new AppLoginVo();
        vo.setToken(token);
        vo.setNeedRegister(false);
        vo.setDistUser(distUser);
        return vo;
    }

    @Override
    public void sendRegisterSmsCode(String phoneNumber) {
        sendSmsCode(SCENE_REGISTER, phoneNumber);
    }

    @Override
    public void sendUpdatePhoneSmsCode(String phoneNumber) {
        sendSmsCode(SCENE_UPDATE_PHONE, phoneNumber);
    }

    private void sendSmsCode(String sceneCode, String phoneNumber) {
        ensureSmsEnabled();
        String normalizedSceneCode = normalizeSceneCode(sceneCode);
        String normalizedPhone = normalizeRequiredPhone(phoneNumber);
        if (isTestMode()) {
            return;
        }

        String lockKey = buildLockKey(normalizedSceneCode, normalizedPhone);
        if (Boolean.TRUE.equals(redisCache.hasKey(lockKey))) {
            throw new ServiceException("短信发送过于频繁，请稍后再试");
        }
        String smsCode = generateSmsCode();
        aliyunSmsService.sendSceneSms(
            normalizedSceneCode,
            normalizedPhone,
            Map.of(resolveTemplateParamName(), smsCode),
            normalizedSceneCode + ":" + System.currentTimeMillis()
        );
        redisCache.setCacheObject(buildCodeKey(normalizedSceneCode, normalizedPhone), smsCode, safeTtlSeconds(), TimeUnit.SECONDS);
        redisCache.setCacheObject(lockKey, "1", safeResendIntervalSeconds(), TimeUnit.SECONDS);
    }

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

    private void verifySmsCode(String sceneCode, String phoneNumber, String smsCode) {
        ensureSmsEnabled();
        String normalizedSceneCode = normalizeSceneCode(sceneCode);
        String normalizedPhone = normalizeRequiredPhone(phoneNumber);
        if (StringUtils.isEmpty(smsCode)) {
            throw new ServiceException("短信验证码不能为空");
        }
        if (isTestMode()) {
            if (!StringUtils.equals(resolveTestCode(), smsCode.trim())) {
                throw new ServiceException("短信验证码不正确");
            }
            return;
        }

        String cacheKey = buildCodeKey(normalizedSceneCode, normalizedPhone);
        String cachedCode = redisCache.getCacheObject(cacheKey);
        if (StringUtils.isEmpty(cachedCode)) {
            throw new ServiceException("短信验证码已过期，请重新获取");
        }
        if (!StringUtils.equals(cachedCode, smsCode.trim())) {
            throw new ServiceException("短信验证码不正确");
        }
        redisCache.deleteObject(cacheKey);
    }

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
            throw new ServiceException("请先完成短信验证码校验或号码认证");
        }
        verifySmsCode(sceneCode, normalizedPhone, smsCode);
        return normalizedPhone;
    }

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
        for (int i = 0; i < CODE_LENGTH; i++) {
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

    private String generateSmsCode() {
        int codeLength = safeCodeLength();
        int bound = (int) Math.pow(10, codeLength);
        return StringUtils.padl(String.valueOf(SECURE_RANDOM.nextInt(bound)), codeLength, '0');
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
