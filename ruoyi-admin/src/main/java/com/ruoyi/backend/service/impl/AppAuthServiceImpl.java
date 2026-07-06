package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.AppLoginDTO;
import com.ruoyi.backend.entity.dto.AppRegisterDTO;
import com.ruoyi.backend.entity.dto.AppLoginUser;
import com.ruoyi.backend.entity.vo.AppLoginVo;
import com.ruoyi.backend.enums.DistUserLevel;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.service.AppTokenService;
import com.ruoyi.backend.service.IAppAuthService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.extend.service.impl.WeChatService;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.dao.DuplicateKeyException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Random;

@Slf4j
@Service
@RequiredArgsConstructor
public class AppAuthServiceImpl implements IAppAuthService {

    private final WeChatService weChatService;
    private final IDistUserService distUserService;
    private final AppTokenService appTokenService;
    private final String CODE_PREFIX = "LC";
    private final int CODE_LENGTH = 6;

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
    @Transactional(rollbackFor = Exception.class)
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
        distUser.setRoleType(DistUserRoleType.OWNER);
        distUser.setLevel(DistUserLevel.OWNER);
        distUser.setStatus(false);
        distUser.setIsStoreEmployee(false);

        // 推广人绑定
        if (dto.getReferrerId() != null) {
            DistUser referrer = distUserService.getById(dto.getReferrerId());
            if (referrer != null) {
                distUser.setReferrerId(dto.getReferrerId());
                distUser.setParentId(dto.getReferrerId());
            }
        }

        // 保存用户（含推广码冲突重试）
        saveWithRetry(distUser);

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

    /**
     * 保存用户，推广码冲突时自动重试（最多3次）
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

    public String generatePromotionCode() {
        String code;
        int retryCount = 0;
        do {
            // 生成随机6位字母数字
            code = CODE_PREFIX + generateRandomCode();
            retryCount++;
            // 防止无限循环（虽然概率极低）
            if (retryCount > 10) {
                throw new ServiceException("生成推广码失败，请重试");
            }
        } while (distUserService.countByPromotionCode(code));
        return code;
    }

    /**
     * 生成指定长度的随机字母数字（大写）
     */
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

}
