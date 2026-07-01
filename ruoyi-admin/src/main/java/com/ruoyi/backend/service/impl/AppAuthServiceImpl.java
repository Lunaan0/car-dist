package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.AppLoginDTO;
import com.ruoyi.backend.entity.dto.AppRegisterDTO;
import com.ruoyi.backend.entity.model.AppLoginUser;
import com.ruoyi.backend.entity.vo.AppLoginVo;
import com.ruoyi.backend.service.AppTokenService;
import com.ruoyi.backend.service.IAppAuthService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.backend.service.WeChatService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AppAuthServiceImpl implements IAppAuthService {

    private final WeChatService weChatService;
    private final IDistUserService distUserService;
    private final AppTokenService appTokenService;

    @Override
    public AppLoginVo login(AppLoginDTO dto) {
        // 1. 微信code换openid
        WeChatService.WeChatSession session = weChatService.code2session(dto.getCode());
        String openid = session.getOpenid();

        // 2. 查dist_user
        DistUser distUser = distUserService.getOne(
                new LambdaQueryWrapper<DistUser>().eq(DistUser::getOpenid, openid));

        AppLoginVo vo = new AppLoginVo();

        if (distUser == null) {
            // 新用户，需要注册
            vo.setNeedRegister(true);
            vo.setOpenid(openid);
            return vo;
        }

        // 检查账号是否停用
        if ("1".equals(distUser.getStatus())) {
            throw new ServiceException("账号已被停用");
        }

        // 3. 签发token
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
    public AppLoginVo register(AppRegisterDTO dto) {
        // 1. 校验手机号唯一
        long count = distUserService.count(
                new LambdaQueryWrapper<DistUser>().eq(DistUser::getPhone, dto.getPhone()));
        if (count > 0) {
            throw new ServiceException("该手机号已被注册");
        }

        // 2. 校验openid未被绑定
        count = distUserService.count(
                new LambdaQueryWrapper<DistUser>().eq(DistUser::getOpenid, dto.getOpenid()));
        if (count > 0) {
            throw new ServiceException("该微信已绑定其他账号");
        }

        // 3. 创建dist_user
        DistUser distUser = new DistUser();
        distUser.setOpenid(dto.getOpenid());
        distUser.setPhone(dto.getPhone());
        distUser.setUsername(dto.getUsername() != null ? dto.getUsername() : ("用户" + dto.getPhone().substring(Math.max(0, dto.getPhone().length() - 4))));
        distUser.setAvatar(dto.getAvatar());
        distUser.setRoleType("owner");
        distUser.setLevel(0);
        distUser.setStatus("0");
        distUser.setIsStoreEmployee("0");

        // 推广人绑定
        if (dto.getReferrerId() != null) {
            DistUser referrer = distUserService.getById(dto.getReferrerId());
            if (referrer != null) {
                distUser.setReferrerId(dto.getReferrerId());
                distUser.setParentId(dto.getReferrerId());
            }
        }

        boolean saved = distUserService.save(distUser);
        if (!saved) {
            throw new ServiceException("注册失败");
        }

        // 4. 签发token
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
}
