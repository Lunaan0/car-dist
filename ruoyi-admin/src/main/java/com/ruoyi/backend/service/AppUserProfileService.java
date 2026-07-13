package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.AppUserIdentityBindDTO;
import com.ruoyi.backend.entity.vo.AppUserProfileVO;

/**
 * App 端个人档案服务。
 */
public interface AppUserProfileService {

    /**
     * 查询当前用户的脱敏个人档案。
     *
     * @param distUserId 当前分销用户 ID
     * @return 适合 App 展示的个人档案
     */
    AppUserProfileVO getProfile(Long distUserId);

    /**
     * 绑定当前用户的姓名和身份证，并返回更新后的脱敏档案。
     *
     * @param distUserId 当前分销用户 ID
     * @param dto 姓名和身份证资料
     * @return 更新后的个人档案
     */
    AppUserProfileVO bindIdentity(Long distUserId, AppUserIdentityBindDTO dto);
}
