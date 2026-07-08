package com.ruoyi.extend.config;

import com.ruoyi.common.utils.StringUtils;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Data
@Component
@ConfigurationProperties(prefix = "aliyun.sms")
public class AliyunSmsProperties {

    private Boolean enabled = false;

    private String regionId = "cn-hangzhou";

    private String domain = "dysmsapi.aliyuncs.com";

    private String accessKeyId = System.getenv("ALIYUN_ACCESS_KEY_ID");

    private String accessKeySecret = System.getenv("ALIYUN_ACCESS_KEY_SECRET");

    private String signName;

    private Map<String, String> templates = new LinkedHashMap<>();

    public boolean isConfigured() {
        return Boolean.TRUE.equals(enabled)
            && StringUtils.isNotEmpty(accessKeyId)
            && StringUtils.isNotEmpty(accessKeySecret)
            && StringUtils.isNotEmpty(signName)
            && StringUtils.isNotEmpty(regionId)
            && StringUtils.isNotEmpty(domain);
    }

    public String getTemplateCode(String sceneCode) {
        if (StringUtils.isEmpty(sceneCode) || templates == null) {
            return null;
        }
        return templates.get(sceneCode.trim());
    }

    public Set<String> getConfiguredSceneCodes() {
        if (templates == null || templates.isEmpty()) {
            return Collections.emptySet();
        }
        return templates.entrySet().stream()
            .filter(entry -> StringUtils.isNotEmpty(entry.getValue()))
            .map(Map.Entry::getKey)
            .collect(Collectors.toCollection(java.util.LinkedHashSet::new));
    }
}
