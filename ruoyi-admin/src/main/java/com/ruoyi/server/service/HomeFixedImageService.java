package com.ruoyi.server.service;

import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.service.ObjectStorageService;
import com.ruoyi.system.domain.SysConfig;
import com.ruoyi.system.service.ISysConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/** 车主首页六个固定图片区块的 OSS 配置。 */
@Service
@RequiredArgsConstructor
public class HomeFixedImageService {
    private static final String CONFIG_PREFIX = "app.home.fixed-image.";
    private static final String UPLOAD_PREFIX = "home-content/media/";
    private static final Map<String, String> SLOTS = Map.of(
        "homePolicy", "政策入口",
        "homeZero", "零首付入口",
        "homeDistributor", "分销商入口",
        "homeDealer", "经销商入口",
        "homePreManual", "售前手册入口",
        "homeAfterManual", "售后手册入口"
    );

    private final ISysConfigService configService;
    private final ObjectStorageService objectStorageService;

    public Map<String, String> listKeys() {
        Map<String, String> result = new LinkedHashMap<>();
        SLOTS.keySet().stream().sorted().forEach(slot ->
            result.put(slot, configService.selectConfigByKey(CONFIG_PREFIX + slot)));
        return result;
    }

    public Map<String, String> listUrls() {
        Map<String, String> result = new LinkedHashMap<>();
        listKeys().forEach((slot, key) -> result.put(slot,
            key == null || key.isBlank() ? "" : objectStorageService.getPublicObjectUrl(key)));
        return result;
    }

    public void save(String slot, String objectKey) {
        String label = SLOTS.get(slot);
        if (label == null) throw new ServiceException("不支持的首页图片位置");
        String key = objectKey == null ? "" : objectKey.trim();
        if (!key.isEmpty()) {
            if (!key.startsWith(UPLOAD_PREFIX)) {
                throw new ServiceException("请先在首页内容页面上传图片");
            }
            var metadata = objectStorageService.headPublicObjectByKey(key);
            if (metadata == null || metadata.getContentType() == null || !metadata.getContentType().startsWith("image/")) {
                throw new ServiceException("首页位置仅支持图片");
            }
        }
        String configKey = CONFIG_PREFIX + slot;
        SysConfig query = new SysConfig();
        query.setConfigKey(configKey);
        var existing = configService.selectConfigList(query).stream()
            .filter(item -> configKey.equals(item.getConfigKey())).findFirst();
        SysConfig config = existing.orElseGet(SysConfig::new);
        config.setConfigName("车主首页图片-" + label);
        config.setConfigKey(configKey);
        config.setConfigValue(key);
        config.setConfigType("N");
        if (existing.isEmpty()) configService.insertConfig(config);
        else configService.updateConfig(config);
    }
}
