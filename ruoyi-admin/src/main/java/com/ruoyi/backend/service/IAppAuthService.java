package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.AppLoginDTO;
import com.ruoyi.backend.entity.dto.AppRegisterDTO;
import com.ruoyi.backend.entity.vo.AppLoginVo;

public interface IAppAuthService {
    AppLoginVo login(AppLoginDTO dto);
    AppLoginVo register(AppRegisterDTO dto);
}
