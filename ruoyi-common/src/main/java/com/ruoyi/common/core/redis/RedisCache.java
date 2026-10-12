package com.ruoyi.common.core.redis;

import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.BoundSetOperations;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.stereotype.Component;

/**
 * spring redis 工具类
 *
 * @author ruoyi
 **/
@SuppressWarnings(value = { "unchecked", "rawtypes" })
@Component
public class RedisCache
{
    private static final DefaultRedisScript<Long> DELETE_IF_VALUE_MATCHES = new DefaultRedisScript<>(
        "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end", Long.class);
    private static final DefaultRedisScript<Long> SET_VALUE_AND_DELETE_COUNTER = new DefaultRedisScript<>(
        "redis.call('set', KEYS[1], ARGV[1], 'EX', ARGV[2]); redis.call('del', KEYS[2]); return 1", Long.class);
    private static final DefaultRedisScript<Long> VERIFY_AND_CONSUME_WITH_FAILURE_LIMIT = new DefaultRedisScript<>(
        "local value = redis.call('get', KEYS[1]); " +
            "if not value then return 0 end; " +
            "if value == ARGV[1] then redis.call('del', KEYS[1]); redis.call('del', KEYS[2]); return 1 end; " +
            "local failures = redis.call('incr', KEYS[2]); " +
            "if failures == 1 then redis.call('expire', KEYS[2], ARGV[3]) end; " +
            "if failures >= tonumber(ARGV[2]) then redis.call('del', KEYS[1]); redis.call('del', KEYS[2]); return 2 end; " +
            "return -1", Long.class);
    private static final DefaultRedisScript<Long> CREATE_PENDING_SMS_VERIFICATION = new DefaultRedisScript<>(
        "if redis.call('exists', KEYS[1]) == 1 then return 0 end; " +
            "redis.call('set', KEYS[1], ARGV[1], 'EX', ARGV[3]); " +
            "redis.call('set', KEYS[2], ARGV[2], 'EX', ARGV[3]); " +
            "redis.call('set', KEYS[3], 'PENDING', 'EX', ARGV[3]); return 1", Long.class);
    private static final DefaultRedisScript<Long> ACTIVATE_SMS_VERIFICATION = new DefaultRedisScript<>(
        "if redis.call('get', KEYS[1]) ~= ARGV[1] then return 0 end; " +
            "local state = redis.call('get', KEYS[3]); " +
            "if state == 'ACTIVE' or state == 'DELIVERED' then return 1 end; " +
            "if state ~= 'PENDING' then return 0 end; redis.call('set', KEYS[3], 'ACTIVE', 'KEEPTTL'); return 1", Long.class);
    private static final DefaultRedisScript<Long> VERIFY_SMS_VERIFICATION = new DefaultRedisScript<>(
        "if redis.call('get', KEYS[1]) ~= ARGV[1] then return 0 end; " +
            "local state = redis.call('get', KEYS[3]); if state == 'PENDING' then return 3 end; " +
            "if state == 'DELIVERY_FAILED' then return 4 end; if state ~= 'ACTIVE' and state ~= 'DELIVERED' then return 0 end; " +
            "local value = redis.call('get', KEYS[2]); if not value then return 0 end; " +
            "if value == ARGV[2] then redis.call('del', KEYS[1]); redis.call('del', KEYS[2]); redis.call('del', KEYS[3]); redis.call('del', KEYS[4]); return 1 end; " +
            "local failures = redis.call('incr', KEYS[4]); if failures == 1 then redis.call('expire', KEYS[4], ARGV[4]) end; " +
            "if failures >= tonumber(ARGV[3]) then redis.call('del', KEYS[1]); redis.call('del', KEYS[2]); redis.call('del', KEYS[3]); redis.call('del', KEYS[4]); return 2 end; return -1", Long.class);
    private static final DefaultRedisScript<Long> MARK_SMS_DELIVERY = new DefaultRedisScript<>(
        "local state = redis.call('get', KEYS[1]); if not state then return 0 end; " +
            "if ARGV[1] == 'DELIVERED' then if state == 'ACTIVE' then redis.call('set', KEYS[1], 'DELIVERED', 'KEEPTTL') end; return 1 end; " +
            "if state == 'ACTIVE' or state == 'PENDING' then redis.call('set', KEYS[1], 'DELIVERY_FAILED', 'KEEPTTL'); redis.call('del', KEYS[2]); return 1 end; return 1", Long.class);
    private static final DefaultRedisScript<String> GET_SMS_VERIFICATION_INDEX = new DefaultRedisScript<>(
        "return redis.call('get', KEYS[1])", String.class);

    @Autowired
    public RedisTemplate redisTemplate;

    /**
     * 缓存基本的对象，Integer、String、实体类等
     *
     * @param key 缓存的键值
     * @param value 缓存的值
     */
    public <T> void setCacheObject(final String key, final T value)
    {
        redisTemplate.opsForValue().set(key, value);
    }

    /**
     * 缓存基本的对象，Integer、String、实体类等
     *
     * @param key 缓存的键值
     * @param value 缓存的值
     * @param timeout 时间
     * @param timeUnit 时间颗粒度
     */
    public <T> void setCacheObject(final String key, final T value, final Integer timeout, final java.util.concurrent.TimeUnit timeUnit)
    {
        redisTemplate.opsForValue().set(key, value, timeout, timeUnit);
    }

    /**
     * 仅当键不存在时写入缓存，并同时设置过期时间。
     *
     * <p>该方法对应 Redis 的 SET key value NX EX 原子语义，适用于验证码重发、幂等令牌等场景；
     * 不允许先查询键是否存在、再写入，否则并发请求会同时穿透判断。</p>
     *
     * @param key 缓存键
     * @param value 缓存值
     * @param timeout 过期时间
     * @param timeUnit 时间单位
     * @return true 表示当前调用成功占位，false 表示键已存在
     */
    public <T> boolean setCacheObjectIfAbsent(final String key, final T value, final long timeout,
                                              final java.util.concurrent.TimeUnit timeUnit)
    {
        return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(key, value, timeout, timeUnit));
    }

    /**
     * 仅当当前值仍等于预期令牌时删除缓存。
     *
     * <p>适用于带过期时间的分布式锁：旧请求超时后，不能删除后续请求重新占用的同一个键。</p>
     *
     * @param key 缓存键
     * @param expectedValue 当前调用持有的令牌
     * @return true 表示删除了当前调用持有的键
     */
    public boolean deleteObjectIfValueMatches(final String key, final Object expectedValue)
    {
        Long deleted = (Long) redisTemplate.execute(DELETE_IF_VALUE_MATCHES, Collections.singletonList(key), expectedValue);
        return deleted != null && deleted > 0;
    }

    /**
     * 原子保存一次性验证码并清除上一轮验证码的错误计数，避免新验证码继承旧验证码的失败次数。
     */
    public <T> void setCacheObjectAndDeleteCounter(final String key, final T value, final long timeout,
                                                   final TimeUnit timeUnit, final String counterKey)
    {
        // FastJSON 的 WriteClassName 会把 Long 序列化成带类型后缀的文本（如 300L），Redis 的 EX 参数不接受这种格式。
        // 验证码仍按 RedisTemplate 的值序列化器写入，只有过期秒数使用纯十进制文本，保证后续读取和校验格式不变。
        byte[] serializedValue = redisTemplate.getValueSerializer().serialize(value);
        redisTemplate.execute(SET_VALUE_AND_DELETE_COUNTER, getSmsScriptArgsSerializer(), null,
            List.of(key, counterKey), serializedValue, timeUnit.toSeconds(timeout));
    }

    /**
     * 原子校验并消费一次性值；错误时计数，达到上限后同时删除一次性值和计数器。
     *
     * <p>返回 1 表示校验成功并已消费，0 表示一次性值不存在，-1 表示校验错误但尚未达到上限，
     * 2 表示本次错误已达到失败上限并作废一次性值。</p>
     */
    public long verifyAndConsumeCacheObject(final String key, final String counterKey, final String submittedValue,
                                            final long maxFailures, final long counterTimeout,
                                            final TimeUnit timeUnit)
    {
        byte[] serializedSubmittedValue = redisTemplate.getValueSerializer().serialize(submittedValue);
        Long result = (Long) redisTemplate.execute(
            VERIFY_AND_CONSUME_WITH_FAILURE_LIMIT,
            getSmsScriptArgsSerializer(),
            null,
            List.of(key, counterKey),
            serializedSubmittedValue,
            maxFailures,
            timeUnit.toSeconds(counterTimeout)
        );
        return result == null ? 0L : result;
    }

    /**
     * 短信验证码脚本同时接收缓存原始值和数值参数：byte[] 表示已按缓存值序列化的验证码，
     * 其他参数按字符串发送，避免 FastJSON 为 Long 附加类型信息后被 Lua/Redis 当作非法数字。
     */
    private RedisSerializer<Object> getSmsScriptArgsSerializer()
    {
        return new RedisSerializer<Object>()
        {
            @Override
            public byte[] serialize(Object argument)
            {
                if (argument instanceof byte[] bytes)
                {
                    return bytes;
                }
                return new StringRedisSerializer().serialize(String.valueOf(argument));
            }

            @Override
            public Object deserialize(byte[] bytes)
            {
                return bytes;
            }
        };
    }

    public boolean createPendingSmsVerification(String indexKey, String verificationId, String codeKey,
                                                String code, String stateKey, long ttlSeconds)
    {
        Long result = (Long) redisTemplate.execute(CREATE_PENDING_SMS_VERIFICATION, new StringRedisSerializer(), null,
            List.of(indexKey, codeKey, stateKey), verificationId, code, String.valueOf(ttlSeconds));
        return result != null && result == 1L;
    }

    public boolean activateSmsVerification(String indexKey, String verificationId, String stateKey)
    {
        Long result = (Long) redisTemplate.execute(ACTIVATE_SMS_VERIFICATION, new StringRedisSerializer(), null,
            List.of(indexKey, stateKey, stateKey), verificationId);
        return result != null && result == 1L;
    }

    public long verifyAndConsumeSmsVerification(String indexKey, String verificationId, String codeKey,
                                                 String stateKey, String counterKey, String submittedCode,
                                                 long maxFailures, long counterTimeoutSeconds)
    {
        Long result = (Long) redisTemplate.execute(VERIFY_SMS_VERIFICATION, new StringRedisSerializer(), null,
            List.of(indexKey, codeKey, stateKey, counterKey), verificationId, submittedCode,
            String.valueOf(maxFailures), String.valueOf(counterTimeoutSeconds));
        return result == null ? 0L : result;
    }

    public boolean markSmsVerificationDelivery(String stateKey, String codeKey, boolean delivered)
    {
        Long result = (Long) redisTemplate.execute(MARK_SMS_DELIVERY, new StringRedisSerializer(), null, List.of(stateKey, codeKey),
            delivered ? "DELIVERED" : "DELIVERY_FAILED");
        return result != null && result == 1L;
    }

    public String getSmsVerificationIndex(String indexKey)
    {
        return (String) redisTemplate.execute(GET_SMS_VERIFICATION_INDEX, new StringRedisSerializer(),
            new StringRedisSerializer(), List.of(indexKey));
    }

    /**
     * 设置有效时间
     *
     * @param key Redis键
     * @param timeout 超时时间
     * @return true=设置成功；false=设置失败
     */
    public boolean expire(final String key, final long timeout)
    {
        return expire(key, timeout, TimeUnit.SECONDS);
    }

    /**
     * 设置有效时间
     *
     * @param key Redis键
     * @param timeout 超时时间
     * @param unit 时间单位
     * @return true=设置成功；false=设置失败
     */
    public boolean expire(final String key, final long timeout, final java.util.concurrent.TimeUnit unit)
    {
        return redisTemplate.expire(key, timeout, unit);
    }

    /**
     * 获取有效时间
     *
     * @param key Redis键
     * @return 有效时间
     */
    public long getExpire(final String key)
    {
        return redisTemplate.getExpire(key);
    }

    /**
     * 判断 key是否存在
     *
     * @param key 键
     * @return true 存在 false不存在
     */
    public Boolean hasKey(String key)
    {
        return redisTemplate.hasKey(key);
    }

    /**
     * 获得缓存的基本对象。
     *
     * @param key 缓存键值
     * @return 缓存键值对应的数据
     */
    public <T> T getCacheObject(final String key)
    {
        ValueOperations<String, T> operation = redisTemplate.opsForValue();
        return operation.get(key);
    }

    /**
     * 删除单个对象
     *
     * @param key
     */
    public boolean deleteObject(final String key)
    {
        return redisTemplate.delete(key);
    }

    /**
     * 删除集合对象
     *
     * @param collection 多个对象
     * @return
     */
    public boolean deleteObject(final Collection collection)
    {
        return redisTemplate.delete(collection) > 0;
    }

    /**
     * 缓存List数据
     *
     * @param key 缓存的键值
     * @param dataList 待缓存的List数据
     * @return 缓存的对象
     */
    public <T> long setCacheList(final String key, final List<T> dataList)
    {
        Long count = redisTemplate.opsForList().rightPushAll(key, dataList);
        return count == null ? 0 : count;
    }

    /**
     * 获得缓存的list对象
     *
     * @param key 缓存的键值
     * @return 缓存键值对应的数据
     */
    public <T> List<T> getCacheList(final String key)
    {
        return redisTemplate.opsForList().range(key, 0, -1);
    }

    /**
     * 缓存Set
     *
     * @param key 缓存键值
     * @param dataSet 缓存的数据
     * @return 缓存数据的对象
     */
    public <T> BoundSetOperations<String, T> setCacheSet(final String key, final Set<T> dataSet)
    {
        BoundSetOperations<String, T> setOperation = redisTemplate.boundSetOps(key);
        Iterator<T> it = dataSet.iterator();
        while (it.hasNext())
        {
            setOperation.add(it.next());
        }
        return setOperation;
    }

    /**
     * 获得缓存的set
     *
     * @param key
     * @return
     */
    public <T> Set<T> getCacheSet(final String key)
    {
        return redisTemplate.opsForSet().members(key);
    }

    /**
     * 缓存Map
     *
     * @param key
     * @param dataMap
     */
    public <T> void setCacheMap(final String key, final Map<String, T> dataMap)
    {
        if (dataMap != null) {
            redisTemplate.opsForHash().putAll(key, dataMap);
        }
    }

    /**
     * 获得缓存的Map
     *
     * @param key
     * @return
     */
    public <T> Map<String, T> getCacheMap(final String key)
    {
        return redisTemplate.opsForHash().entries(key);
    }

    /**
     * 往Hash中存入数据
     *
     * @param key Redis键
     * @param hKey Hash键
     * @param value 值
     */
    public <T> void setCacheMapValue(final String key, final String hKey, final T value)
    {
        redisTemplate.opsForHash().put(key, hKey, value);
    }

    /**
     * 获取Hash中的数据
     *
     * @param key Redis键
     * @param hKey Hash键
     * @return Hash中的对象
     */
    public <T> T getCacheMapValue(final String key, final String hKey)
    {
        HashOperations<String, String, T> opsForHash = redisTemplate.opsForHash();
        return opsForHash.get(key, hKey);
    }

    /**
     * 获取多个Hash中的数据
     *
     * @param key Redis键
     * @param hKeys Hash键集合
     * @return Hash对象集合
     */
    public <T> List<T> getMultiCacheMapValue(final String key, final Collection<Object> hKeys)
    {
        return redisTemplate.opsForHash().multiGet(key, hKeys);
    }

    /**
     * 删除Hash中的某条数据
     *
     * @param key Redis键
     * @param hKey Hash键
     * @return 是否成功
     */
    public boolean deleteCacheMapValue(final String key, final String hKey)
    {
        return redisTemplate.opsForHash().delete(key, hKey) > 0;
    }

    /**
     * 获得缓存的基本对象列表
     *
     * @param pattern 字符串前缀
     * @return 对象列表
     */
    public Collection<String> keys(final String pattern)
    {
        return redisTemplate.keys(pattern);
    }
}
