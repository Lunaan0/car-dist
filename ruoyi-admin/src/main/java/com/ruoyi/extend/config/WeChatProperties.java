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
    /** auto、miniprogram、mobile_app；仅影响登录，不影响小程序订阅消息。 */
    private String loginMode = "auto";
    private MobileApp mobileApp = new MobileApp();
    private Subscribe subscribe = new Subscribe();

    /**
     * 开发阶段允许使用 mock 完整演练通知分发，但绝不访问微信接口；生产环境切换为 wechat 后才允许真实发送。
     */
    public boolean isMockSubscribeMode() {
        return subscribe == null || StringUtils.isEmpty(subscribe.getMode()) || "mock".equalsIgnoreCase(subscribe.getMode());
    }

    public boolean isWechatSubscribeMode() {
        return subscribe != null && "wechat".equalsIgnoreCase(subscribe.getMode());
    }

    public String getResolvedLoginMode() {
        String mode = StringUtils.defaultIfEmpty(loginMode, "auto").trim().toLowerCase();
        if (!"auto".equals(mode) && !"miniprogram".equals(mode) && !"mobile_app".equals(mode)) {
            throw new IllegalStateException("WECHAT_LOGIN_MODE 仅支持 auto、miniprogram 或 mobile_app");
        }
        return mode;
    }

    @Data
    public static class MobileApp {
        private String appId;
        private String appSecret;
    }

    /**
     * 未显式指定时根据发送模式推导版本，保证上线只需切换发送模式即可使用正式版，开发模式则保持开发版。
     */
    public String getResolvedMiniprogramState() {
        String configuredState = subscribe == null ? null : subscribe.getMiniprogramState();
        return StringUtils.isEmpty(configuredState) ? (isWechatSubscribeMode() ? "formal" : "developer") : configuredState;
    }

    /**
     * 真实发送模式必须配置小程序凭据；模板可来自数据库场景配置或 YAML，因此不在启动阶段强制限定来源。
     */
    public void validateSubscribeConfiguration() {
        if (isMockSubscribeMode()) {
            return;
        }
        if (!isWechatSubscribeMode()) {
            throw new IllegalStateException("wechat.subscribe.mode 仅支持 mock 或 wechat");
        }
        if (StringUtils.isEmpty(appId) || StringUtils.isEmpty(appSecret)) {
            throw new IllegalStateException("真实微信订阅消息模式必须配置 WECHAT_APP_ID 和 WECHAT_APP_SECRET");
        }
        String state = getResolvedMiniprogramState();
        if (!"formal".equals(state) && !"developer".equals(state) && !"trial".equals(state)) {
            throw new IllegalStateException("WECHAT_MINIPROGRAM_STATE 仅支持 formal、developer 或 trial");
        }
    }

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

    public boolean isPersistentTemplate(String templateId) {
        if (StringUtils.isEmpty(templateId) || subscribe == null || StringUtils.isEmpty(subscribe.getPermanentTemplateIds())) {
            return false;
        }
        return java.util.Arrays.stream(subscribe.getPermanentTemplateIds().split(","))
            .map(String::trim)
            .anyMatch(templateId::equals);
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

        /** mock 为开发模拟发送，wechat 为真实微信发送。 */
        private String mode = "mock";

        /** 可选覆盖小程序版本；为空时由发送模式自动推导。 */
        private String miniprogramState;

        private String permanentTemplateIds;

        private Map<String, String> templates = new LinkedHashMap<>();

        private Map<String, String> pages = new LinkedHashMap<>();
    }
}
