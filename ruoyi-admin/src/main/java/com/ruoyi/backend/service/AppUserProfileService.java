package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.entity.dto.AppUserIdentityBindDTO;
import com.ruoyi.backend.entity.dto.AppUserAvatarUpdateDTO;
import com.ruoyi.backend.entity.dto.AppUserPasswordUpdateDTO;
import com.ruoyi.backend.entity.dto.AppUserNicknameUpdateDTO;
import com.ruoyi.backend.entity.vo.AppUserProfileVO;
import com.ruoyi.backend.utils.AppIdentityProfileSupport;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * App 端个人档案服务。
 *
 * <p>档案查询时同时加载用户、门店和上级信息；身份和联系方式由展示模型统一脱敏，
 * 不向前端返回数据库中的完整证件号。</p>
 */
@Service
@RequiredArgsConstructor
public class AppUserProfileService {

    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final AppAvatarService appAvatarService;
    private final IDistCompanyService distCompanyService;
    private final DistributorEligibilityService distributorEligibilityService;

    public AppUserProfileVO getProfile(Long distUserId) {
        DistUser user = getRequiredUser(distUserId);
        normalizeStoredAvatarObjectKey(user);
        String storeName = resolveStoreName(user.getStoreId());
        String parentName = resolveParentName(user.getParentId());
        applyCompanyToUser(user);
        return buildProfile(user, storeName, parentName);
    }

    @Transactional(rollbackFor = Exception.class)
    public AppUserProfileVO bindIdentity(Long distUserId, AppUserIdentityBindDTO dto) {
        String realName = dto.getRealName().trim();
        String idCardNo = dto.getIdCardNo().trim().toUpperCase();
        // 当前阶段不校验姓名内容、身份证长度或校验位；输入层的非空约束仍保证不会保存空资料。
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
        String storeName = resolveStoreName(user.getStoreId());
        String parentName = resolveParentName(user.getParentId());
        applyCompanyToUser(user);
        return buildProfile(user, storeName, parentName);
    }

    @Transactional(rollbackFor = Exception.class)
    public String updateAvatar(Long distUserId, AppUserAvatarUpdateDTO dto) {
        return appAvatarService.updateAvatar(distUserId, dto.getObjectKey());
    }

    /** 修改显示昵称，不触碰实名资料和手机号登录凭据。 */
    @Transactional(rollbackFor = Exception.class)
    public AppUserProfileVO updateNickname(Long distUserId, AppUserNicknameUpdateDTO dto) {
        DistUser user = getRequiredUser(distUserId);
        user.setUsername(dto.getNickname().trim());
        if (!distUserService.updateById(user)) {
            throw new ServiceException("姓名修改失败，请稍后重试");
        }
        return getProfile(distUserId);
    }

    /**
     * 修改当前 App 用户自己的登录密码。
     *
     * <p>这里不能复用后台管理员的密码重置入口：后台重置依赖管理数据权限且不校验旧密码，
     * App 自助修改必须先验证原密码，防止仅持有短期登录令牌的人直接接管账号。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public void updatePassword(Long distUserId, AppUserPasswordUpdateDTO dto) {
        DistUser user = getRequiredUser(distUserId);
        if (StringUtils.isEmpty(user.getPassword())
                || !SecurityUtils.matchesPassword(dto.getOldPassword(), user.getPassword())) {
            throw new ServiceException("旧密码不正确");
        }
        if (SecurityUtils.matchesPassword(dto.getNewPassword(), user.getPassword())) {
            throw new ServiceException("新密码不能与旧密码相同");
        }
        user.setPassword(SecurityUtils.encryptPassword(dto.getNewPassword()));
        if (!distUserService.updateById(user)) {
            throw new ServiceException("密码修改失败，请稍后重试");
        }
    }

    /**
     * 供同一用户域的轻量信息接口复用，确保旧公开 URL 读取后会被归一为 objectKey。
     */
    public String normalizeStoredAvatarObjectKey(DistUser user) {
        return appAvatarService.normalizeStoredAvatarObjectKey(user);
    }

    private DistUser getRequiredUser(Long distUserId) {
        DistUser user = distUserService.getById(distUserId);
        if (user == null) {
            throw new ServiceException("用户不存在");
        }
        return user;
    }

    /**
     * 查询归属门店名称；门店不存在或 storeId 为空时返回空字符串。
     */
    private String resolveStoreName(Long storeId) {
        if (storeId == null) {
            return "";
        }
        DistStore store = distStoreService.getById(storeId);
        return store != null && store.getStoreName() != null ? store.getStoreName() : "";
    }

    /**
     * 查询上级用户真实姓名；parentId 为空时返回空字符串。
     */
    private String resolveParentName(Long parentId) {
        if (parentId == null) {
            return "";
        }
        DistUser parent = distUserService.getById(parentId);
        if (parent == null) {
            return "";
        }
        return StringUtils.isNotEmpty(parent.getRealName()) ? parent.getRealName() : parent.getUsername();
    }

    private void applyCompanyToUser(DistUser user) {
        DistCompany company = distCompanyService.resolveForUser(user.getId());
        if (company != null) {
            user.setCompanyId(company.getId());
            user.setCompanyName(company.getCompanyName());
            user.setCompanyType(company.getCompanyType());
        }
    }

    private AppUserProfileVO buildProfile(DistUser user, String storeName, String parentName) {
        AppUserProfileVO profile = AppIdentityProfileSupport.buildProfile(user, storeName, parentName);
        if (com.ruoyi.backend.utils.DistUserIdentitySupport.hasOwnerIdentity(user)
                && !distributorEligibilityService.canPromote(user)) {
            profile.setPromotionCode(null);
        }
        return profile;
    }
}
