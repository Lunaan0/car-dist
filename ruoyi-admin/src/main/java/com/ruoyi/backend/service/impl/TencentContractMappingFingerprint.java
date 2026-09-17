package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.entity.domain.DistContractTemplate;
import com.ruoyi.backend.entity.domain.DistContractTemplateFieldMapping;
import com.ruoyi.common.exception.ServiceException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * 电子签主体和模板配置的不可逆摘要。
 *
 * <p>摘要不包含 SecretId/SecretKey，只用于判断“联机校验通过后配置是否被改写”。</p>
 */
public final class TencentContractMappingFingerprint {
    private TencentContractMappingFingerprint() {
    }

    public static String subject(DistCompany company) {
        if (company == null) return null;
        return sha256(String.join("\u001f",
            value(company.getTencentOrganizationId()),
            value(company.getTencentOrganizationName()),
            value(company.getTencentOperatorUserId()),
            value(company.getTencentSignerName()),
            value(company.getTencentSignerMobile()),
            value(company.getTencentSealId())));
    }

    public static String template(DistContractTemplate template,
                                  List<DistContractTemplateFieldMapping> mappings) {
        if (template == null) return null;
        StringBuilder raw = new StringBuilder(String.join("\u001f",
            value(template.getId()), value(template.getTemplateKey()), value(template.getTemplateCode()),
            value(template.getTemplateVersion()), value(template.getOrganizationRecipientId()),
            value(template.getPersonRecipientId()), value(template.getCounterpartyOrganizationRecipientId()),
            value(template.getApplicableCompanyType()), value(template.getProviderCode()),
            value(template.getEnabled())));
        if (mappings != null) {
            mappings.stream().filter(Objects::nonNull)
                .sorted(Comparator.comparing(TencentContractMappingFingerprint::mappingSortKey))
                .forEach(mapping -> raw.append("\u001e").append(mappingSortKey(mapping)));
        }
        return sha256(raw.toString());
    }

    private static String mappingSortKey(DistContractTemplateFieldMapping mapping) {
        return String.join("\u001f", value(mapping.getComponentName()), value(mapping.getSourceKey()),
            value(mapping.getValueType()), value(mapping.getTransformType()), value(mapping.getRequired()),
            value(mapping.getDefaultValue()), value(mapping.getEnabled()));
    }

    private static String value(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static String sha256(String raw) {
        try {
            return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new ServiceException("无法生成腾讯电子签配置摘要");
        }
    }
}
