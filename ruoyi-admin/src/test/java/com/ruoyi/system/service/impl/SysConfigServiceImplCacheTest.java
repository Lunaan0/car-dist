package com.ruoyi.system.service.impl;

import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.system.mapper.SysConfigMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SysConfigServiceImplCacheTest {

    @Test
    void shouldCacheMissingConfigKeyToAvoidRepeatedDatabaseLookups() {
        SysConfigMapper configMapper = mock(SysConfigMapper.class);
        RedisCache redisCache = mock(RedisCache.class);
        Map<String, Object> cacheValues = new HashMap<>();
        when(redisCache.getCacheObject(anyString())).thenAnswer(invocation ->
            cacheValues.get(invocation.getArgument(0)));
        doAnswer(invocation -> {
            cacheValues.put(invocation.getArgument(0), invocation.getArgument(1));
            return null;
        }).when(redisCache).setCacheObject(anyString(), any());

        SysConfigServiceImpl service = new SysConfigServiceImpl();
        ReflectionTestUtils.setField(service, "configMapper", configMapper);
        ReflectionTestUtils.setField(service, "redisCache", redisCache);

        assertEquals("", service.selectConfigByKey("dist.reward.manager.cents"));
        assertEquals("", service.selectConfigByKey("dist.reward.manager.cents"));

        verify(configMapper, times(1)).selectConfig(any());
    }
}
