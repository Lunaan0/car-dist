package com.ruoyi.backend.service;


import com.ruoyi.backend.entity.dto.AppLoginUser;
import com.ruoyi.common.constant.CacheConstants;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.uuid.IdUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.util.concurrent.TimeUnit;
@Component
@RequiredArgsConstructor
public class AppTokenService {

    /** 令牌有效期（默认30天） */
    @Value("${app.token.expire-time}")
    private int expireTime;

    private final RedisCache redisCache;

    /**
     * 创建令牌
     */
    public String createToken(AppLoginUser appLoginUser) {
        String token = IdUtils.fastUUID();
        appLoginUser.setToken(token);
        appLoginUser.setLoginTime(System.currentTimeMillis());
        appLoginUser.setExpireTime(appLoginUser.getLoginTime() + expireTime * 60 * 1000L);
        refreshToken(appLoginUser);
        return token;
    }

    /**
     * 根据请求token获取登录用户
     */
    public AppLoginUser getLoginUser(String token) {
        if (StringUtils.isEmpty(token)) {
            return null;
        }
        String key = getTokenKey(token);
        return redisCache.getCacheObject(key);
    }

    /**
     * 刷新令牌有效期
     */
    public void refreshToken(AppLoginUser appLoginUser) {
        appLoginUser.setLoginTime(System.currentTimeMillis());
        appLoginUser.setExpireTime(appLoginUser.getLoginTime() + expireTime * 60 * 1000L);
        String key = getTokenKey(appLoginUser.getToken());
        // App token 本身只是随机 UUID，用户身份快照必须落到 Redis；
        // 后续 AppTokenFilter 依靠这份快照恢复 AppUserContext。
        redisCache.setCacheObject(key, appLoginUser, expireTime, TimeUnit.MINUTES);
    }

    /**
     * 删除令牌（退出登录）
     */
    public void removeToken(String token) {
        if (StringUtils.isNotEmpty(token)) {
            redisCache.deleteObject(getTokenKey(token));
        }
    }

    private String getTokenKey(String token) {
        return CacheConstants.APP_LOGIN_TOKEN_KEY + token;
    }
}
