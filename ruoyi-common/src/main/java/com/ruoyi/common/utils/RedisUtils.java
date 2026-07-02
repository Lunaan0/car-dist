package com.ruoyi.common.utils;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import com.ruoyi.common.utils.spring.SpringUtils;

/**
 * Redis 通用静态工具类。
 *
 * <p>通过 {@link SpringUtils} 获取 Spring 容器中的 {@link RedisTemplate} 实例，
 * 封装常用的 Redis 操作，支持在非 Spring 管理的类中直接静态调用。</p>
 *
 * <p>使用示例：</p>
 * <pre>{@code
 * // 存入并设置过期时间
 * RedisUtils.setCacheObject("user:1", user, Duration.ofMinutes(30));
 *
 * // 获取
 * User user = RedisUtils.getCacheObject("user:1");
 *
 * // 删除
 * RedisUtils.deleteObject("user:1");
 *
 * // 判断是否存在
 * boolean exists = RedisUtils.hasKey("user:1");
 * }</pre>
 *
 * @author Liuwl
 * @since 2026-07-02
 */
@SuppressWarnings({ "unchecked", "rawtypes" })
public class RedisUtils {

    /** RedisTemplate 缓存，懒加载避免重复从 Spring 容器获取 */
    private static volatile RedisTemplate redisTemplate;

    private RedisUtils() {
        // 工具类，禁止实例化
    }

    /**
     * 获取 RedisTemplate 实例（懒加载），通过 Bean 名称 "redisTemplate" 精确匹配，
     * 避免与 stringRedisTemplate 冲突。
     *
     * @return RedisTemplate 实例
     * @throws IllegalStateException 当 RedisTemplate 未在 Spring 容器中配置时抛出
     */
    private static RedisTemplate getRedisTemplate() {
        if (redisTemplate == null) {
            synchronized (RedisUtils.class) {
                if (redisTemplate == null) {
                    redisTemplate = SpringUtils.getBean("redisTemplate");
                    if (redisTemplate == null) {
                        throw new IllegalStateException("RedisTemplate 未在 Spring 容器中找到，请检查 Redis 配置");
                    }
                }
            }
        }
        return redisTemplate;
    }

    // ==================== 基本 KV 操作 ====================

    /**
     * 缓存基本的对象，如 Integer、String、实体类等。
     *
     * @param key   缓存键
     * @param value 缓存值
     * @param <T>   值类型
     */
    public static <T> void setCacheObject(final String key, final T value) {
        getRedisTemplate().opsForValue().set(key, value);
    }

    /**
     * 缓存基本的对象并设置过期时间。
     *
     * @param key      缓存键
     * @param value    缓存值
     * @param timeout  过期时间
     * @param timeUnit 时间单位
     * @param <T>      值类型
     */
    public static <T> void setCacheObject(final String key, final T value,
                                          final long timeout, final TimeUnit timeUnit) {
        getRedisTemplate().opsForValue().set(key, value, timeout, timeUnit);
    }

    /**
     * 缓存基本的对象并设置过期时间。
     *
     * @param key      缓存键
     * @param value    缓存值
     * @param duration 过期时间（使用 java.time.Duration）
     * @param <T>      值类型
     */
    public static <T> void setCacheObject(final String key, final T value, final Duration duration) {
        getRedisTemplate().opsForValue().set(key, value, duration);
    }

    /**
     * 获取缓存的基本对象。
     *
     * @param key 缓存键
     * @param <T> 值类型
     * @return 缓存键对应的数据，不存在时返回 null
     */
    public static <T> T getCacheObject(final String key) {
        ValueOperations<String, T> operation = getRedisTemplate().opsForValue();
        return operation.get(key);
    }

    // ==================== 过期时间操作 ====================

    /**
     * 设置缓存键的过期时间。
     *
     * @param key      缓存键
     * @param timeout  过期时间
     * @param timeUnit 时间单位
     * @return true=设置成功，false=设置失败
     */
    public static boolean expire(final String key, final long timeout, final TimeUnit timeUnit) {
        Boolean result = getRedisTemplate().expire(key, timeout, timeUnit);
        return Boolean.TRUE.equals(result);
    }

    /**
     * 获取缓存键的剩余过期时间。
     *
     * @param key      缓存键
     * @param timeUnit 时间单位
     * @return 剩余过期时间，-1 表示永久有效，-2 表示 key 不存在或已过期
     */
    public static long getExpire(final String key, final TimeUnit timeUnit) {
        Long expire = getRedisTemplate().getExpire(key, timeUnit);
        return expire != null ? expire : -2L;
    }

    // ==================== Key 判断与删除 ====================

    /**
     * 判断缓存键是否存在。
     *
     * @param key 缓存键
     * @return true=存在，false=不存在
     */
    public static boolean hasKey(final String key) {
        Boolean result = getRedisTemplate().hasKey(key);
        return Boolean.TRUE.equals(result);
    }

    /**
     * 删除单个缓存键。
     *
     * @param key 缓存键
     * @return true=删除成功，false=删除失败
     */
    public static boolean deleteObject(final String key) {
        Boolean result = getRedisTemplate().delete(key);
        return Boolean.TRUE.equals(result);
    }
}