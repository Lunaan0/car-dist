package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.config.AppAuthSmsCodeProperties;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.AppLoginDTO;
import com.ruoyi.backend.entity.dto.AppRegisterDTO;
import com.ruoyi.backend.entity.dto.AppUserPhoneUpdateDTO;
import com.ruoyi.backend.entity.vo.AppLoginVo;
import com.ruoyi.backend.enums.DistUserLevel;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.service.AppTokenService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.extend.service.impl.AliyunPhoneAuthService;
import com.ruoyi.extend.service.impl.AliyunSmsAuthService;
import com.ruoyi.extend.service.impl.WeChatService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AppAuthServiceImplTest {

    @Mock
    private WeChatService weChatService;

    @Mock
    private IDistUserService distUserService;

    @Mock
    private AppTokenService appTokenService;

    @Mock
    private RedisCache redisCache;

    @Mock
    private AliyunSmsAuthService aliyunSmsAuthService;

    @Mock
    private AliyunPhoneAuthService aliyunPhoneAuthService;

    private AppAuthServiceImpl appAuthService;

    @BeforeEach
    void setUp() {
        AppAuthSmsCodeProperties properties = new AppAuthSmsCodeProperties();
        properties.setEnabled(true);
        properties.setTestModeEnabled(true);
        properties.setTestCode("123456");
        appAuthService = new AppAuthServiceImpl(
            weChatService,
            distUserService,
            appTokenService,
            redisCache,
            aliyunPhoneAuthService,
            aliyunSmsAuthService,
            properties
        );
    }

    @Test
    void shouldUseVerifiedPhoneWhenRegistering() {
        AppRegisterDTO dto = new AppRegisterDTO();
        dto.setOpenid("openid-1");
        dto.setPhoneAuthAccessToken("token-1");
        dto.setUsername("测试用户");
        dto.setPassword("123456");

        when(aliyunPhoneAuthService.getMobileByToken("token-1")).thenReturn("13800138000");
        when(distUserService.count(any())).thenReturn(0L);
        when(distUserService.countByPromotionCode(anyString())).thenReturn(false);
        when(distUserService.save(any(DistUser.class))).thenAnswer(invocation -> {
            DistUser user = invocation.getArgument(0);
            user.setId(100L);
            return true;
        });
        when(appTokenService.createToken(any())).thenReturn("app-token");

        AppLoginVo result = appAuthService.register(dto);

        ArgumentCaptor<DistUser> userCaptor = ArgumentCaptor.forClass(DistUser.class);
        verify(distUserService).save(userCaptor.capture());
        assertEquals("13800138000", userCaptor.getValue().getPhone());
        org.junit.jupiter.api.Assertions.assertTrue(SecurityUtils.matchesPassword("123456", userCaptor.getValue().getPassword()));
        assertEquals("app-token", result.getToken());
        assertFalse(result.getNeedRegister());
    }

    @Test
    void shouldLoginByPhonePasswordForOrganizationUser() {
        DistUser distUser = buildDistUser(DistUserRoleType.SALESMAN, DistUserLevel.SALESMAN);
        AppLoginDTO dto = new AppLoginDTO();
        dto.setType("PASSWORD");
        dto.setPhone("13800138000");
        dto.setPassword("123456");

        when(distUserService.getOne(any(), eq(false))).thenReturn(distUser);
        when(appTokenService.createToken(any())).thenReturn("app-token");

        AppLoginVo result = appAuthService.login(dto);

        assertEquals("app-token", result.getToken());
        assertEquals(distUser, result.getDistUser());
        verifyNoInteractions(weChatService);
    }

    @Test
    void shouldRejectOwnerWhenUsingPhonePasswordLogin() {
        DistUser distUser = buildDistUser(DistUserRoleType.OWNER, DistUserLevel.OWNER);
        AppLoginDTO dto = new AppLoginDTO();
        dto.setType("PASSWORD");
        dto.setPhone("13800138000");
        dto.setPassword("123456");

        when(distUserService.getOne(any(), eq(false))).thenReturn(distUser);

        assertThrows(ServiceException.class, () -> appAuthService.login(dto));
        verifyNoInteractions(appTokenService);
    }

    @Test
    void shouldDispatchWechatLoginByType() {
        WeChatService.WeChatSession session = new WeChatService.WeChatSession();
        session.setOpenid("openid-1");
        DistUser distUser = buildDistUser(DistUserRoleType.OWNER, DistUserLevel.OWNER);
        AppLoginDTO dto = new AppLoginDTO();
        dto.setType("WECHAT");
        dto.setCode("wx-code");

        when(weChatService.code2session("wx-code")).thenReturn(session);
        when(distUserService.getOne(any())).thenReturn(distUser);
        when(appTokenService.createToken(any())).thenReturn("wechat-token");

        AppLoginVo result = appAuthService.login(dto);

        assertEquals("wechat-token", result.getToken());
    }

    @Test
    void shouldUpdatePhoneByVerifiedPhone() {
        DistUser distUser = new DistUser();
        distUser.setId(100L);
        distUser.setPhone("13700137000");
        AppUserPhoneUpdateDTO dto = new AppUserPhoneUpdateDTO();
        dto.setPhone("13800138000");
        dto.setSmsCode("123456");

        when(distUserService.getById(100L)).thenReturn(distUser);
        when(distUserService.count(any())).thenReturn(0L);
        when(redisCache.getCacheObject("app:auth:sms:code:app_update_phone:13800138000")).thenReturn("123456");

        appAuthService.updatePhone(100L, dto);

        assertEquals("13800138000", distUser.getPhone());
        verify(distUserService).updateById(distUser);
    }

    @Test
    void shouldSkipAliyunWhenSendingCodeInTestMode() {
        appAuthService.sendRegisterSmsCode("13800138000");

        verify(redisCache).hasKey("app:auth:sms:lock:app_register:13800138000");
        verifyNoInteractions(aliyunSmsAuthService);
    }

    @Test
    void shouldResolvePhoneFromPhoneAuthToken() {
        when(aliyunPhoneAuthService.getMobileByToken("access-token")).thenReturn("13800138000");

        String result = appAuthService.resolvePhoneByAccessToken("access-token");

        assertEquals("13800138000", result);
    }

    @Test
    void shouldRejectMismatchedPhoneBetweenInputAndPhoneAuthResultWhenRegistering() {
        AppRegisterDTO dto = new AppRegisterDTO();
        dto.setOpenid("openid-1");
        dto.setPhone("13900139000");
        dto.setPhoneAuthAccessToken("access-token");

        when(aliyunPhoneAuthService.getMobileByToken("access-token")).thenReturn("13800138000");

        assertThrows(ServiceException.class, () -> appAuthService.register(dto));
    }

    @Test
    void shouldRejectPhoneWhenAlreadyUsedByAnotherUser() {
        DistUser distUser = new DistUser();
        distUser.setId(10L);
        AppUserPhoneUpdateDTO dto = new AppUserPhoneUpdateDTO();
        dto.setPhone("13800138000");
        dto.setSmsCode("123456");

        when(distUserService.getById(10L)).thenReturn(distUser);
        when(redisCache.getCacheObject("app:auth:sms:code:app_update_phone:13800138000")).thenReturn("123456");
        when(distUserService.count(any())).thenReturn(1L);

        assertThrows(ServiceException.class, () -> appAuthService.updatePhone(10L, dto));
    }

    private DistUser buildDistUser(DistUserRoleType roleType, DistUserLevel level) {
        DistUser distUser = new DistUser();
        distUser.setId(10L);
        distUser.setPhone("13800138000");
        distUser.setPassword(SecurityUtils.encryptPassword("123456"));
        distUser.setRoleType(roleType);
        distUser.setLevel(level);
        distUser.setStatus(false);
        distUser.setJobStatus("active");
        return distUser;
    }
}
