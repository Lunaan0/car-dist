package com.ruoyi.server.provider.money;

import com.ruoyi.server.config.MoneyGatewayProperties;
import com.ruoyi.server.config.MoneyGatewayProperties.MerchantProfile;
import com.ruoyi.server.config.MoneyGatewayProperties.Mode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

/** 真实网络调用共享商户滚动秒额度；限流或 Redis 不可用时保留原单等待恢复。 */
@Component
@RequiredArgsConstructor
public class MoneyChannelRequestLimiter {
    // Redis 时间避免节点时钟偏差；Lua 原子清理/计数/认领，拒绝请求不追加条目。
    static final DefaultRedisScript<Long> CLAIM = new DefaultRedisScript<>("""
        redis.replicate_commands()
        local clock = redis.call('TIME')
        local now = clock[1] * 1000 + math.floor(clock[2] / 1000)
        redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', now - 1000)
        if redis.call('ZCARD', KEYS[1]) >= tonumber(ARGV[1]) then return 0 end
        redis.call('ZADD', KEYS[1], now, ARGV[2])
        redis.call('PEXPIRE', KEYS[1], 2000)
        return 1
        """, Long.class);
    private final MoneyGatewayProperties properties;
    private final StringRedisTemplate redis;

    public void acquire(MerchantProfile profile) {
        if (profile.getMode() == Mode.MOCK) return;
        int limit=properties.getChannelRequestsPerSecond();
        if (limit<1 || limit>1000 || profile.getProvider()==null || profile.getMode()==null
            || profile.getMerchantId()==null || profile.getMerchantId().isBlank()) throw new ChannelDeferredException();
        try {
            String identity=profile.getProvider().name()+":"+profile.getMode().name()+":"+profile.getMerchantId();
            String digest=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8)));
            // 不含 AppID/配置版本；同商户多应用、收退款与出款共享额度，键中不暴露商户号。
            Long result=redis.execute(CLAIM,List.of("money:channel-budget:"+digest),Integer.toString(limit),UUID.randomUUID().toString());
            if (!Long.valueOf(1).equals(result)) throw new ChannelDeferredException();
        } catch (ChannelDeferredException deferred) {throw deferred;}
        catch (Exception failure) {throw new ChannelDeferredException();}
    }
}
