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
@ConfigurationProperties(prefix = "wechat")
public class WeChatProperties {
    private String appId;
    private String appSecret;
    private Subscribe subscribe = new Subscribe();

    public String getTemplateId(String sceneCode) {
        if (StringUtils.isEmpty(sceneCode) || subscribe == null || subscribe.getTemplates() == null) {
            return null;
        }
        return subscribe.getTemplates().get(sceneCode.trim());
    }

    public String getPagePath(String sceneCode) {
        if (StringUtils.isEmpty(sceneCode) || subscribe == null || subscribe.getPages() == null) {
            return null;
        }
        return subscribe.getPages().get(sceneCode.trim());
    }

    public boolean hasTemplateConfig(String sceneCode) {
        return StringUtils.isNotEmpty(getTemplateId(sceneCode));
    }

    public Set<String> getConfiguredTemplateScenes() {
        if (subscribe == null || subscribe.getTemplates() == null || subscribe.getTemplates().isEmpty()) {
            return Collections.emptySet();
        }
        return subscribe.getTemplates().entrySet().stream()
            .filter(entry -> StringUtils.isNotEmpty(entry.getValue()))
            .map(Map.Entry::getKey)
            .collect(Collectors.toCollection(java.util.LinkedHashSet::new));
    }

    @Data
    public static class Subscribe {

        private Map<String, String> templates = new LinkedHashMap<>();

        private Map<String, String> pages = new LinkedHashMap<>();
    }
}
