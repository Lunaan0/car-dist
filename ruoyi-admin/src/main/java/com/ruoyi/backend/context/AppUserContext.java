package com.ruoyi.backend.context;

import com.ruoyi.backend.entity.domain.DistUser;

public class AppUserContext {

    private static final ThreadLocal<Long> DIST_USER_ID = new ThreadLocal<>();
    private static final ThreadLocal<DistUser> DIST_USER = new ThreadLocal<>();

    public static void setDistUserId(Long distUserId) {
        DIST_USER_ID.set(distUserId);
    }

    public static Long getDistUserId() {
        return DIST_USER_ID.get();
    }

    public static void setDistUser(DistUser distUser) {
        DIST_USER.set(distUser);
    }

    public static DistUser getDistUser() {
        return DIST_USER.get();
    }

    public static void clear() {
        DIST_USER_ID.remove();
        DIST_USER.remove();
    }
}
