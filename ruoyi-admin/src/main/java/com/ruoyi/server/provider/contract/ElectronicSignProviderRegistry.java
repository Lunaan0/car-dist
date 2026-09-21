package com.ruoyi.server.provider.contract;

import com.ruoyi.common.exception.ServiceException;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 电子签提供方注册表，避免默认配置切换后误用历史合同的签署通道。 */
@Component
public class ElectronicSignProviderRegistry {
    private final Map<String, ElectronicSignProvider> providers = new LinkedHashMap<>();

    public ElectronicSignProviderRegistry(List<ElectronicSignProvider> providerList) {
        for (ElectronicSignProvider provider : providerList) {
            ElectronicSignProvider previous = providers.putIfAbsent(provider.providerCode(), provider);
            if (previous != null) {
                throw new IllegalStateException("电子签提供方编码重复：" + provider.providerCode());
            }
        }
    }

    public ElectronicSignProvider require(String providerCode) {
        ElectronicSignProvider provider = providers.get(providerCode);
        if (provider == null) {
            throw new ServiceException("合同指定的电子签提供方不可用：" + providerCode);
        }
        return provider;
    }

    public boolean supports(String providerCode) {
        return providers.containsKey(providerCode);
    }
}
