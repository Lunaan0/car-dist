package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.AppLoginDTO;
import com.ruoyi.backend.entity.dto.AppLoginSelectDTO;
import com.ruoyi.backend.entity.dto.AppRegisterDTO;
import com.ruoyi.backend.entity.dto.AppUserPhoneUpdateDTO;
import com.ruoyi.backend.entity.vo.AppLoginVo;
import com.ruoyi.backend.entity.vo.AppRegistrationStoreVO;
import jakarta.servlet.http.HttpServletRequest;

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
    void sendUpdatePhoneSmsCode(String phoneNumber);
    void sendSensitiveOperationSmsCode(String phoneNumber);
    void verifySensitiveOperationSmsCode(String phoneNumber, String smsCode);
    String resolvePhoneByAccessToken(String accessToken);

    void updatePhone(Long distUserId, AppUserPhoneUpdateDTO dto);
}
