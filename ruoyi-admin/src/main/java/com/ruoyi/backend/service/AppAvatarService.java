package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * App 客户端头像对象键服务。
 *
 * <p>业务表只保存公开桶的 objectKey。访问 URL 具有环境和有效期属性，必须由客户端在展示前通过对象存储读取接口获取，
 * 不能作为业务字段持久化。</p>
 */
@Service
@RequiredArgsConstructor
public class AppAvatarService {

    private static final String AVATAR_OBJECT_KEY_PREFIX = "avatar/";

    private final IDistUserService distUserService;
    private final ObjectStorageService objectStorageService;

    /**
     * 校验并保存当前用户头像对象键。生成预签名读取地址会同时确认对象位于公开桶且确实存在，生成结果不参与持久化。
     */
    @Transactional(rollbackFor = Exception.class)
    public String updateAvatar(Long distUserId, String objectKey) {
        String normalizedObjectKey = validateUploadedAvatarObjectKey(objectKey);

        DistUser user = distUserService.getRequiredAppUser(distUserId);
        user.setAvatar(normalizedObjectKey);
        if (!distUserService.updateById(user)) {
            throw new ServiceException("头像更新失败，请稍后重试");
        }
        return normalizedObjectKey;
    }

    /**
     * 注册等尚未持有已创建用户记录的场景也要复用同一条 objectKey 校验规则。
     */
    public String validateUploadedAvatarObjectKey(String objectKey) {
        String normalizedObjectKey = requireAvatarObjectKey(objectKey);
        objectStorageService.createPresignedGetUrl(null, normalizedObjectKey);
        return normalizedObjectKey;
    }

    /**
     * 将历史保存的本系统公开 URL 惰性迁移为 objectKey；非本系统历史地址保持原样，避免读取旧资料时中断。
     */
    @Transactional(rollbackFor = Exception.class)
    public String normalizeStoredAvatarObjectKey(DistUser user) {
        String avatar = StringUtils.trim(user.getAvatar());
        if (StringUtils.isEmpty(avatar) || !avatar.startsWith("http")) {
            return avatar;
        }
        String objectKey;
        try {
            objectKey = requireAvatarObjectKey(objectStorageService.resolvePublicObjectKey(avatar));
            objectStorageService.createPresignedGetUrl(null, objectKey);
        } catch (ServiceException ignored) {
            // 旧数据可能是项目迁移前的外部头像 URL，读取阶段不阻断用户资料；新写入已不允许此类地址。
            return avatar;
        }
        user.setAvatar(objectKey);
        if (!distUserService.updateById(user)) {
            throw new ServiceException("历史头像对象键迁移失败，请稍后重试");
        }
        return objectKey;
    }

    private String requireAvatarObjectKey(String objectKey) {
        String normalizedObjectKey = StringUtils.trim(objectKey);
        if (StringUtils.isEmpty(normalizedObjectKey) || !normalizedObjectKey.startsWith(AVATAR_OBJECT_KEY_PREFIX)) {
            throw new ServiceException("头像必须使用 avatar 目录中的对象键");
        }
        return normalizedObjectKey;
    }
}
