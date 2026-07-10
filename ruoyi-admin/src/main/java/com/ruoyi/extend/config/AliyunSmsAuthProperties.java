package com.ruoyi.extend.config;

import com.ruoyi.common.utils.StringUtils;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Data
@Component
@ConfigurationProperties(prefix = "aliyun.sms-auth")
public class AliyunSmsAuthProperties {

    private Boolean enabled = false;

    private String endpoint = "dypnsapi.aliyuncs.com";

    private String accessKeyId = System.getenv("ALIYUN_ACCESS_KEY_ID");

    private String accessKeySecret = System.getenv("ALIYUN_ACCESS_KEY_SECRET");

    private String signName;

    private String templateCode;

    private String schemeName;

    private String countryCode = "86";

    private Long codeType = 1L;

    private Long duplicatePolicy = 1L;

    private Boolean returnVerifyCode = false;

    private Map<String, String> templateCodes = new HashMap<>();

    private Map<String, String> schemeNames = new HashMap<>();

    /**
     * 保留无参方法供旧调用方判断整体配置状态。
     * 这里允许只配置场景级模板，因为注册和换绑手机号通常会拆成不同短信认证模板。
     */
    public boolean isConfigured() {
        return isBaseConfigured() && hasAnyTemplateCode();
    }

    public boolean isConfigured(String sceneCode) {
        return isBaseConfigured() && StringUtils.isNotEmpty(resolveTemplateCode(sceneCode));
    }

    public boolean isBaseConfigured() {
        return Boolean.TRUE.equals(enabled)
            && StringUtils.isNotEmpty(accessKeyId)
            && StringUtils.isNotEmpty(accessKeySecret)
            && StringUtils.isNotEmpty(endpoint)
            && StringUtils.isNotEmpty(signName);
    }

    public List<String> missingBaseConfigNames() {
        List<String> names = new ArrayList<>();
        if (!Boolean.TRUE.equals(enabled)) {
            names.add("aliyun.sms-auth.enabled");
        }
        if (StringUtils.isEmpty(accessKeyId)) {
            names.add("ALIYUN_ACCESS_KEY_ID");
        }
        if (StringUtils.isEmpty(accessKeySecret)) {
            names.add("ALIYUN_ACCESS_KEY_SECRET");
        }
        if (StringUtils.isEmpty(endpoint)) {
            names.add("aliyun.sms-auth.endpoint");
        }
        if (StringUtils.isEmpty(signName)) {
            names.add("ALIYUN_SMS_AUTH_SIGN_NAME");
        }
        return names;
    }

    public List<String> missingSceneConfigNames(String sceneCode) {
        List<String> names = new ArrayList<>();
        if (StringUtils.isEmpty(resolveTemplateCode(sceneCode))) {
            names.add("ALIYUN_SMS_AUTH_" + normalizeEnvScene(sceneCode) + "_TEMPLATE_CODE 或 ALIYUN_SMS_AUTH_TEMPLATE_CODE");
        }
        return names;
    }

    private boolean hasAnyTemplateCode() {
        if (StringUtils.isNotEmpty(templateCode)) {
            return true;
        }
        if (templateCodes == null || templateCodes.isEmpty()) {
            return false;
        }
        return templateCodes.values().stream().anyMatch(StringUtils::isNotEmpty);
    }

    public String resolveTemplateCode(String sceneCode) {
        String sceneTemplateCode = templateCodes == null ? null : templateCodes.get(sceneCode);
        return StringUtils.isNotEmpty(sceneTemplateCode) ? sceneTemplateCode.trim() : trimToNull(templateCode);
    }

    public String resolveSchemeName(String sceneCode) {
        String sceneSchemeName = schemeNames == null ? null : schemeNames.get(sceneCode);
        return StringUtils.isNotEmpty(sceneSchemeName) ? sceneSchemeName.trim() : trimToNull(schemeName);
    }

    public String resolveCountryCode() {
        return StringUtils.isEmpty(countryCode) ? "86" : countryCode.trim();
    }

    private String trimToNull(String value) {
        return StringUtils.isEmpty(value) ? null : value.trim();
    }

    private String normalizeEnvScene(String sceneCode) {
        if (StringUtils.isEmpty(sceneCode)) {
            return "APP";
        }
        return sceneCode.trim().toUpperCase().replace('-', '_');
    }
}
