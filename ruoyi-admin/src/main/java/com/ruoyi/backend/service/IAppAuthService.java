package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.AppLoginDTO;
import com.ruoyi.backend.entity.dto.AppRegisterDTO;
import com.ruoyi.backend.entity.dto.AppUserPhoneUpdateDTO;
import com.ruoyi.backend.entity.vo.AppLoginVo;

public interface IAppAuthService {
    AppLoginVo login(AppLoginDTO dto);
    AppLoginVo register(AppRegisterDTO dto);
    void sendRegisterSmsCode(String phoneNumber);
    void sendUpdatePhoneSmsCode(String phoneNumber);
    String resolvePhoneByAccessToken(String accessToken);

    void updatePhone(Long distUserId, AppUserPhoneUpdateDTO dto);
}
