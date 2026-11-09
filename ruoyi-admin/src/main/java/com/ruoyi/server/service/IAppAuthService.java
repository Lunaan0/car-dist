package com.ruoyi.server.service;

import com.ruoyi.server.entity.dto.*;
import com.ruoyi.server.entity.vo.AppLoginVo;
import com.ruoyi.server.entity.vo.AppRegistrationStoreVO;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.multipart.MultipartFile;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;

import java.util.List;

/**
 * App 认证与账户绑定服务。
 *
 * <p>登录、注册、手机号验证和换绑均由服务端完成身份校验。客户端提交的手机号不能直接信任，
 * 必须经短信验证或号码认证 accessToken 解析后才可写入用户资料。</p>
 */
public interface IAppAuthService {
    AppLoginVo login(AppLoginDTO dto);

    AppLoginVo selectLoginAccount(AppLoginSelectDTO dto);
    AppLoginVo register(AppRegisterDTO dto);
    AppLoginVo register(AppRegisterDTO dto, HttpServletRequest request);
    List<AppRegistrationStoreVO> listSalesmanRegistrationStores();
    void sendRegisterSmsCode(String phoneNumber);
    void sendPasswordResetSmsCode(String phoneNumber);
    boolean handlePasswordResetSmsReceipt(String verificationId, boolean delivered);
    com.ruoyi.server.entity.vo.AppPasswordResetChallengeVO verifyPasswordResetSmsCode(AppPasswordResetVerifyDTO dto);
    void resetPassword(AppPasswordResetDTO dto);
    void sendWechatMobileBindSmsCode(String phoneNumber);
    AppLoginVo completeWechatMobileBind(AppWechatMobileCompleteDTO dto);
    AppLoginVo registerWechatMobile(AppWechatMobileRegisterDTO dto, HttpServletRequest request);
    ObjectStorageUploadVo uploadWechatRegistrationIdCard(String registrationToken, MultipartFile file);
    void sendUpdatePhoneSmsCode(String phoneNumber);
    void sendSensitiveOperationSmsCode(String phoneNumber);
    void verifySensitiveOperationSmsCode(String phoneNumber, String smsCode);
    String resolvePhoneByAccessToken(String accessToken);

    void updatePhone(Long distUserId, AppUserPhoneUpdateDTO dto);
}
