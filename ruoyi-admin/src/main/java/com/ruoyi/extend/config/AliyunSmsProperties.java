package com.ruoyi.extend.config;

import com.ruoyi.common.utils.StringUtils;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Data
@Component
@ConfigurationProperties(prefix = "aliyun.sms")
public class AliyunSmsProperties {

    /**
     * Spring 以 Java Properties 语义读取 .env 时，未转义的 UTF-8 字节会被按 ISO-8859-1
     * 解码。必须用同一字符集反向取回原始字节；Windows-1252 无法编码 C1 控制字符，
     * 会导致“市”等中文字符对应的错码无法恢复。
     */
    private static final Charset ISO_8859_1 = StandardCharsets.ISO_8859_1;

    private Boolean enabled = false;

    private String regionId = "cn-hangzhou";

    private String domain = "dysmsapi.aliyuncs.com";

    private String accessKeyId = System.getenv("ALIYUN_ACCESS_KEY_ID");

    private String accessKeySecret = System.getenv("ALIYUN_ACCESS_KEY_SECRET");

    private String signName;

    private Map<String, String> templates = new LinkedHashMap<>();

    /**
     * 兼容历史 .env 将 UTF-8 中文按 ISO-8859-1 读取后的错码。根治方式仍是使用 Unicode
     * 转义；这里仅防止旧部署在完成配置迁移前把乱码签名发送给短信服务。
     * 仅当原值含有典型错码字符、且修复结果确实包含汉字时才恢复；正常中文、英文签名和无法确认的值均原样保留。
     */
    public void setSignName(String signName) {
        this.signName = repairIso88591Mojibake(signName);
    }

    private String repairIso88591Mojibake(String value) {
        if (StringUtils.isEmpty(value)
            || value.codePoints().anyMatch(Character::isIdeographic)
            || !containsCommonMojibakeMarker(value)) {
            return value;
        }

        try {
            ByteBuffer originalBytes = ISO_8859_1.newEncoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .encode(CharBuffer.wrap(value));
            String repaired = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(originalBytes)
                .toString();
            return repaired.codePoints().anyMatch(Character::isIdeographic) ? repaired : value;
        } catch (CharacterCodingException ignored) {
            // 不能完整还原时保留部署配置原值，避免把合法签名转换成另一个值。
            return value;
        }
    }

    private boolean containsCommonMojibakeMarker(String value) {
        return value.indexOf('\u00E6') >= 0
            || value.indexOf('\u00E5') >= 0
            || value.indexOf('\u00E7') >= 0
            || value.indexOf('\u00E8') >= 0
            || value.indexOf('\u00E4') >= 0
            || value.indexOf('\u00C3') >= 0
            || value.indexOf('\u00E2') >= 0;
    }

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
