package com.ruoyi.system.service.impl;

import java.util.Collection;
import java.util.Date;
import java.util.List;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.ruoyi.common.constant.CacheConstants;
import com.ruoyi.common.constant.UserConstants;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.core.text.Convert;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.SysConfig;
import com.ruoyi.system.mapper.SysConfigMapper;
import com.ruoyi.system.service.ISysConfigService;

/**
 * 参数配置 服务层实现
 * 
 * @author ruoyi
 */
@Service
public class SysConfigServiceImpl implements ISysConfigService
{
    /**
     * Redis 中的配置值本身是字符串，无法仅通过 null 区分“缓存未命中”和“该配置不存在”。
     * 使用不可能作为正常系统参数值的 NUL 标记缓存不存在的键，避免业务代码回退默认值时每次都访问数据库。
     */
    private static final String CACHE_NULL_VALUE = "__RUOYI_SYS_CONFIG_NULL__\u0000";

    /**
     * 规则类配置除值以外还会使用最后更新时间作为业务生效边界。该元数据与配置值同生命周期维护，
     * 避免业务请求为了读取更新时间而绕过 Redis 执行列表模糊查询。
     */
    private static final String CACHE_UPDATE_TIME_KEY_PREFIX = "metadata:update_time:";

    @Autowired
    private SysConfigMapper configMapper;

    @Autowired
    private RedisCache redisCache;

    /**
     * 项目启动时，初始化参数到缓存
     */
    @PostConstruct
    public void init()
    {
        loadingConfigCache();
    }

    /**
     * 查询参数配置信息
     * 
     * @param configId 参数配置ID
     * @return 参数配置信息
     */
    @Override
    public SysConfig selectConfigById(Long configId)
    {
        SysConfig config = new SysConfig();
        config.setConfigId(configId);
        return configMapper.selectConfig(config);
    }

    /**
     * 根据键名查询参数配置信息
     * 
     * @param configKey 参数key
     * @return 参数键值
     */
    @Override
    public String selectConfigByKey(String configKey)
    {
        String configValue = Convert.toStr(redisCache.getCacheObject(getCacheKey(configKey)));
        if (StringUtils.isNotEmpty(configValue))
        {
            return CACHE_NULL_VALUE.equals(configValue) ? StringUtils.EMPTY : configValue;
        }
        SysConfig config = new SysConfig();
        config.setConfigKey(configKey);
        SysConfig retConfig = configMapper.selectConfig(config);
        if (StringUtils.isNotNull(retConfig))
        {
            cacheConfig(retConfig);
            return retConfig.getConfigValue();
        }
        redisCache.setCacheObject(getCacheKey(configKey), CACHE_NULL_VALUE);
        redisCache.setCacheObject(getCacheUpdateTimeKey(configKey), CACHE_NULL_VALUE);
        return StringUtils.EMPTY;
    }

    /**
     * 根据键名从 Redis 获取配置最后更新时间。启动预热、插入和更新都会同步写入该值；
     * 仅兼容升级后 Redis 中仍缺少元数据的存量缓存时，才按精确 key 回源一次数据库并补齐缓存。
     */
    @Override
    public Date selectConfigUpdateTimeByKey(String configKey)
    {
        String cachedValue = Convert.toStr(redisCache.getCacheObject(getCacheUpdateTimeKey(configKey)));
        if (StringUtils.isNotEmpty(cachedValue))
        {
            if (CACHE_NULL_VALUE.equals(cachedValue))
            {
                return null;
            }
            try
            {
                return new Date(Long.parseLong(cachedValue));
            }
            catch (NumberFormatException ex)
            {
                // 元数据缓存损坏时删除后回源，不能把错误的时间边界带入分佣计算。
                redisCache.deleteObject(getCacheUpdateTimeKey(configKey));
            }
        }
        SysConfig config = new SysConfig();
        config.setConfigKey(configKey);
        SysConfig retConfig = configMapper.selectConfig(config);
        if (StringUtils.isNull(retConfig))
        {
            redisCache.setCacheObject(getCacheUpdateTimeKey(configKey), CACHE_NULL_VALUE);
            return null;
        }
        cacheConfig(retConfig);
        return getConfigUpdateTime(retConfig);
    }

    /**
     * 获取验证码开关
     * 
     * @return true开启，false关闭
     */
    @Override
    public boolean selectCaptchaEnabled()
    {
        String captchaEnabled = selectConfigByKey("sys.account.captchaEnabled");
        if (StringUtils.isEmpty(captchaEnabled))
        {
            return true;
        }
        return Convert.toBool(captchaEnabled);
    }

    /**
     * 查询参数配置列表
     * 
     * @param config 参数配置信息
     * @return 参数配置集合
     */
    @Override
    public List<SysConfig> selectConfigList(SysConfig config)
    {
        return configMapper.selectConfigList(config);
    }

    /**
     * 新增参数配置
     * 
     * @param config 参数配置信息
     * @return 结果
     */
    @Override
    public int insertConfig(SysConfig config)
    {
        int row = configMapper.insertConfig(config);
        if (row > 0)
        {
            cacheConfig(config);
        }
        return row;
    }

    /**
     * 修改参数配置
     * 
     * @param config 参数配置信息
     * @return 结果
     */
    @Override
    public int updateConfig(SysConfig config)
    {
        SysConfig temp = configMapper.selectConfigById(config.getConfigId());
        if (!StringUtils.equals(temp.getConfigKey(), config.getConfigKey()))
        {
            redisCache.deleteObject(getCacheKey(temp.getConfigKey()));
            redisCache.deleteObject(getCacheUpdateTimeKey(temp.getConfigKey()));
        }

        int row = configMapper.updateConfig(config);
        if (row > 0)
        {
            cacheConfig(config);
        }
        return row;
    }

    /**
     * 批量删除参数信息
     * 
     * @param configIds 需要删除的参数ID
     */
    @Override
    public void deleteConfigByIds(Long[] configIds)
    {
        for (Long configId : configIds)
        {
            SysConfig config = selectConfigById(configId);
            if (StringUtils.equals(UserConstants.YES, config.getConfigType()))
            {
                throw new ServiceException(String.format("内置参数【%1$s】不能删除 ", config.getConfigKey()));
            }
            configMapper.deleteConfigById(configId);
            redisCache.deleteObject(getCacheKey(config.getConfigKey()));
            redisCache.deleteObject(getCacheUpdateTimeKey(config.getConfigKey()));
        }
    }

    /**
     * 加载参数缓存数据
     */
    @Override
    public void loadingConfigCache()
    {
        List<SysConfig> configsList = configMapper.selectConfigList(new SysConfig());
        for (SysConfig config : configsList)
        {
            cacheConfig(config);
        }
    }

    /**
     * 清空参数缓存数据
     */
    @Override
    public void clearConfigCache()
    {
        Collection<String> keys = redisCache.keys(CacheConstants.SYS_CONFIG_KEY + "*");
        redisCache.deleteObject(keys);
    }

    /**
     * 重置参数缓存数据
     */
    @Override
    public void resetConfigCache()
    {
        clearConfigCache();
        loadingConfigCache();
    }

    /**
     * 校验参数键名是否唯一
     * 
     * @param config 参数配置信息
     * @return 结果
     */
    @Override
    public boolean checkConfigKeyUnique(SysConfig config)
    {
        Long configId = StringUtils.isNull(config.getConfigId()) ? -1L : config.getConfigId();
        SysConfig info = configMapper.checkConfigKeyUnique(config.getConfigKey());
        if (StringUtils.isNotNull(info) && info.getConfigId().longValue() != configId.longValue())
        {
            return UserConstants.NOT_UNIQUE;
        }
        return UserConstants.UNIQUE;
    }

    /**
     * 设置cache key
     * 
     * @param configKey 参数键
     * @return 缓存键key
     */
    private String getCacheKey(String configKey)
    {
        return CacheConstants.SYS_CONFIG_KEY + configKey;
    }

    private String getCacheUpdateTimeKey(String configKey)
    {
        return CacheConstants.SYS_CONFIG_KEY + CACHE_UPDATE_TIME_KEY_PREFIX + configKey;
    }

    private void cacheConfig(SysConfig config)
    {
        redisCache.setCacheObject(getCacheKey(config.getConfigKey()), config.getConfigValue());
        Date updateTime = getConfigUpdateTime(config);
        if (updateTime == null)
        {
            redisCache.deleteObject(getCacheUpdateTimeKey(config.getConfigKey()));
            return;
        }
        redisCache.setCacheObject(getCacheUpdateTimeKey(config.getConfigKey()), String.valueOf(updateTime.getTime()));
    }

    private Date getConfigUpdateTime(SysConfig config)
    {
        return config.getUpdateTime() == null ? config.getCreateTime() : config.getUpdateTime();
    }
}
