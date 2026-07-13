package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.AppUserIdentityBindDTO;
import com.ruoyi.backend.entity.vo.AppUserProfileVO;
import com.ruoyi.backend.service.AppUserProfileService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.backend.utils.AppIdentityProfileSupport;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * App 端个人档案服务实现。
 */
@Service
@RequiredArgsConstructor
public class AppUserProfileServiceImpl implements AppUserProfileService {

    private final IDistUserService distUserService;

    @Override
    public AppUserProfileVO getProfile(Long distUserId) {
        DistUser user = getRequiredUser(distUserId);
        return AppIdentityProfileSupport.buildProfile(user);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppUserProfileVO bindIdentity(Long distUserId, AppUserIdentityBindDTO dto) {
        String realName = dto.getRealName().trim();
        String idCardNo = dto.getIdCardNo().trim().toUpperCase();
        if (realName.isEmpty()) {
            throw new ServiceException("请输入姓名");
        }
        if (!AppIdentityProfileSupport.isValidIdCardNo(idCardNo)) {
            throw new ServiceException("身份证号码格式不正确");
        }
        if (distUserService.exists(new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getIdCardNo, idCardNo)
            .ne(DistUser::getId, distUserId))) {
            throw new ServiceException("该身份证已绑定其他账号");
        }

        DistUser user = getRequiredUser(distUserId);
        user.setRealName(realName);
        user.setIdCardNo(idCardNo);
        if (!distUserService.updateById(user)) {
            throw new ServiceException("身份证绑定失败，请稍后重试");
        }
        return AppIdentityProfileSupport.buildProfile(user);
    }

    private DistUser getRequiredUser(Long distUserId) {
        DistUser user = distUserService.getById(distUserId);
        if (user == null) {
            throw new ServiceException("用户不存在");
        }
        return user;
    }
}
