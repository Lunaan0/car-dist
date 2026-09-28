package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.domain.DistCompany;
import com.ruoyi.server.entity.dto.AppUserIdentityBindDTO;
import com.ruoyi.server.entity.dto.AppUserPasswordUpdateDTO;
import com.ruoyi.server.entity.dto.AppUserNicknameUpdateDTO;
import com.ruoyi.server.entity.vo.AppUserProfileVO;
import com.ruoyi.server.utils.AppIdentityProfileSupport;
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
    private final PromotionCodeService promotionCodeService;

    public AppUserProfileVO getProfile(Long distUserId) {
        DistUser user = getRequiredUser(distUserId);
        appAvatarService.normalizeStoredAvatarObjectKey(user);
        String storeName = resolveStoreName(user.getStoreId());
        String parentName = resolveParentName(user.getParentId());
        applyCompanyToUser(user);
        return buildProfile(user, storeName, parentName);
    }

    @Transactional(rollbackFor = Exception.class)
    public AppUserProfileVO bindIdentity(Long distUserId, AppUserIdentityBindDTO dto) {
        String realName = StringUtils.trimToEmpty(dto.getRealName());
        if (StringUtils.isEmpty(realName)) {
            throw new ServiceException("真实姓名不能为空");
        }
        if (!realName.matches("^[\\p{L}\\p{M}·•\\s]{2,30}$")) {
            throw new ServiceException("真实姓名格式不正确");
        }
        String idCardNo = StringUtils.trimToEmpty(dto.getIdCardNo()).toUpperCase();
        if (StringUtils.isEmpty(idCardNo)) {
            throw new ServiceException("身份证号不能为空");
        }
        if (!AppIdentityProfileSupport.isValidIdCardNo(idCardNo)) {
            throw new ServiceException("身份证号格式不正确");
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
        String storeName = resolveStoreName(user.getStoreId());
        String parentName = resolveParentName(user.getParentId());
        applyCompanyToUser(user);
        return AppIdentityProfileSupport.buildProfile(user, storeName, parentName);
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
        if (com.ruoyi.server.utils.DistUserIdentitySupport.hasOwnerIdentity(user)
                && distributorEligibilityService.canPromote(user)) {
            // 定金已到账的历史用户可能尚未走过新的合同事件补码流程，首次查询档案时幂等补齐。
            profile.setPromotionCode(promotionCodeService.assignOwnerCodeIfMissing(user.getId()));
        } else if (com.ruoyi.server.utils.DistUserIdentitySupport.hasOwnerIdentity(user)) {
            profile.setPromotionCode(null);
        }
        return profile;
    }

}
