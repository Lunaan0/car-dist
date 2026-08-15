package com.ruoyi.backend.utils;

import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.enums.DistUserRoleType;

/** 识别同一账号在组织角色之外保留的车主身份。 */
public final class DistUserIdentitySupport {
    private DistUserIdentitySupport() { }

    public static boolean hasOwnerIdentity(DistUser user) {
        return user != null && (user.getRoleType() == DistUserRoleType.OWNER
            || Boolean.TRUE.equals(user.getOwnerWechatEnabled()));
    }
}
