package com.ruoyi.server.service;

import com.alibaba.fastjson2.JSON;
import com.ruoyi.server.entity.dto.AppLoginUser;
import com.ruoyi.common.constant.CacheConstants;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.uuid.IdUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class AppTokenService {

    /** 令牌有效期（默认30天） */
    /**
     * 允许 IDE DevTools 重启、精简测试上下文等未加载主 YAML 的场景使用默认值。
     * 正常运行时 application.yml 或外部环境变量仍可覆盖该值。
     */
    @Value("${app.token.expire-time:43200}")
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
        String previousToken = getActiveUserToken(appLoginUser.getDistUserId());
        if (StringUtils.isNotEmpty(previousToken) && !StringUtils.equals(previousToken, token)) {
            redisCache.deleteObject(getTokenKey(previousToken));
        }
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
        AppLoginUser loginUser = getCachedLoginUser(getTokenKey(token));
        if (loginUser == null || loginUser.getDistUserId() == null) {
            return null;
        }

        String activeToken = getActiveUserToken(loginUser.getDistUserId());
        if (StringUtils.isEmpty(activeToken)) {
            /*
             * Tokens created before the per-user index was introduced still
             * contain a valid user snapshot. Let the first request recover
             * that user and claim the only active App token; later requests
            * carrying any other historical token are rejected below.
             */
            saveActiveUserToken(loginUser.getDistUserId(), token);
            removeOtherHistoricalUserTokens(loginUser.getDistUserId(), token);
            return loginUser;
        }

        // The per-user index is the source of truth when a user has logged in
        // again. It also closes the short race where an old snapshot remains.
        return StringUtils.equals(token, activeToken) ? loginUser : null;
    }

    /**
     * 刷新令牌有效期
     */
    public void refreshToken(AppLoginUser appLoginUser) {
        appLoginUser.setLoginTime(System.currentTimeMillis());
        appLoginUser.setExpireTime(appLoginUser.getLoginTime() + expireTime * 60 * 1000L);
        String key = getTokenKey(appLoginUser.getToken());
        // App token 本身只是随机 UUID，用户身份快照必须落到 Redis；
        // 后续 AppTokenFilter 依靠这份快照恢复 App 端 SecurityContext。
        redisCache.setCacheObject(key, appLoginUser, expireTime, TimeUnit.MINUTES);
        saveActiveUserToken(appLoginUser.getDistUserId(), appLoginUser.getToken());
    }

    /**
     * 删除令牌（退出登录）
     */
    public void removeToken(String token) {
        if (StringUtils.isNotEmpty(token)) {
            AppLoginUser loginUser = getCachedLoginUser(getTokenKey(token));
            redisCache.deleteObject(getTokenKey(token));
            if (loginUser != null && loginUser.getDistUserId() != null
                    && StringUtils.equals(token, getActiveUserToken(loginUser.getDistUserId()))) {
                redisCache.deleteObject(getUserTokenKey(loginUser.getDistUserId()));
            }
        }
    }

    /**
     * 按分销用户 ID 强制注销当前 App 会话。
     *
     * 每个用户只维护一个有效 App token，用户 ID 到 token 的索引是唯一可信来源。
     * 通过既有 removeToken 处理删除，能同时清理 token 快照及用户索引，并避免在
     * 并发重新登录时误删新 token。
     *
     * @param distUserId 分销用户 ID
     * @return 是否存在并注销了有效 App 会话
     */
    public boolean forceLogout(Long distUserId) {
        String activeToken = getActiveUserToken(distUserId);
        if (StringUtils.isEmpty(activeToken)) {
            return false;
        }
        removeToken(activeToken);
        return true;
    }

    /**
     * 统计指定用户中仍持有有效 App 会话的数量。
     *
     * <p>用户 Token 索引和 Token 快照必须同时存在才计为在线，避免把已注销或已被新设备
     * 替换的旧会话纳入统计。该方法只接受服务端已完成门店范围校验后的用户 ID 集合。</p>
     */
    public int countOnlineUsers(Collection<Long> distUserIds) {
        if (distUserIds == null || distUserIds.isEmpty()) {
            return 0;
        }
        int onlineCount = 0;
        for (Long distUserId : distUserIds) {
            String token = getActiveUserToken(distUserId);
            if (StringUtils.isEmpty(token)) {
                continue;
            }
            AppLoginUser loginUser = getCachedLoginUser(getTokenKey(token));
            if (loginUser != null && StringUtils.equals(token, loginUser.getToken())) {
                onlineCount++;
            }
        }
        return onlineCount;
    }

    /**
     * 读取 App token 对应的用户快照，并兼容通用 Redis 序列化器返回的 JSONObject。
     *
     * <p>App token 缓存的业务结构固定为 AppLoginUser，但 RedisTemplate 使用 Object.class
     * 反序列化历史 JSON 时可能只能恢复成 JSONObject。所有读取入口都在这里转为实体，
     * 避免登录校验、退出登录、在线人数统计和历史 token 清理发生运行时类型转换异常。</p>
     */
    private AppLoginUser getCachedLoginUser(String key) {
        Object cachedValue = redisCache.getCacheObject(key);
        if (cachedValue == null) {
            return null;
        }
        if (cachedValue instanceof AppLoginUser loginUser) {
            return loginUser;
        }
        return JSON.parseObject(JSON.toJSONString(cachedValue), AppLoginUser.class);
    }

    private String getTokenKey(String token) {
        return CacheConstants.APP_LOGIN_TOKEN_KEY + token;
    }

    private String getActiveUserToken(Long distUserId) {
        return distUserId == null ? null : redisCache.getCacheObject(getUserTokenKey(distUserId));
    }

    private void saveActiveUserToken(Long distUserId, String token) {
        if (distUserId != null && StringUtils.isNotEmpty(token)) {
            redisCache.setCacheObject(getUserTokenKey(distUserId), token, expireTime, TimeUnit.MINUTES);
        }
    }

    /**
     * One-time cleanup for tokens issued before the user-token index existed.
     * Normal logins know the previous token directly and never need this scan.
     */
    private void removeOtherHistoricalUserTokens(Long distUserId, String currentToken) {
        Collection<String> tokenKeys = redisCache.keys(CacheConstants.APP_LOGIN_TOKEN_KEY + "*");
        if (tokenKeys == null || tokenKeys.isEmpty()) {
            return;
        }
        String currentTokenKey = getTokenKey(currentToken);
        for (String tokenKey : tokenKeys) {
            if (StringUtils.equals(currentTokenKey, tokenKey)) {
                continue;
            }
            AppLoginUser historicalLoginUser = getCachedLoginUser(tokenKey);
            if (historicalLoginUser != null && distUserId.equals(historicalLoginUser.getDistUserId())) {
                redisCache.deleteObject(tokenKey);
            }
        }
    }

    private String getUserTokenKey(Long distUserId) {
        return CacheConstants.APP_LOGIN_USER_TOKEN_KEY + distUserId;
    }
}
