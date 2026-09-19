package com.ruoyi.server.utils;

import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.enums.DistUserRoleType;

/** 识别同一账号在组织角色之外保留的车主身份。 */
public final class DistUserIdentitySupport {
    private DistUserIdentitySupport() { }

    public static boolean hasOwnerIdentity(DistUser user) {
        return user != null && (user.getRoleType() == DistUserRoleType.OWNER
            || Boolean.TRUE.equals(user.getOwnerWechatEnabled()));
    }
}
