package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.ruoyi.backend.entity.domain.DistContractTemplate;
import com.ruoyi.backend.entity.dto.DistContractTemplateSaveDTO;
import com.ruoyi.backend.enums.ContractType;
import com.ruoyi.backend.mapper.DistCompanyMapper;
import com.ruoyi.backend.mapper.DistContractTemplateMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 企宗电子签模板映射服务。
 *
 * <p>企宗后台是模板角色、签署顺序和控件的唯一事实来源。本服务只维护业务合同类型、
 * 代理级别与企宗模板资源之间的映射，并在新合同创建时冻结必要标识。旧流程配置表不参与
 * 新合同解析，只由历史合同已经冻结的快照继续读取。</p>
 */
@Service
@RequiredArgsConstructor
public class QizongTemplateMappingService {
    public static final String PROVIDER_CODE = "qizong";

    private static final List<String> COMPANY_TYPES = List.of("group", "province", "city", "district", "store");
    private static final Map<String, String> REQUIRED_COMPANY_TYPE = Map.of(
        ContractType.PROVINCE_OPERATION.getValue(), "province",
        ContractType.CITY_OPERATION.getValue(), "city",
        ContractType.DISTRICT_OPERATION.getValue(), "district"
    );

    private final DistContractTemplateMapper templateMapper;
    private final DistCompanyMapper companyMapper;
    private final ObjectMapper objectMapper;

    public List<DistContractTemplate> list(String enabled) {
        return templateMapper.selectList(new LambdaQueryWrapper<DistContractTemplate>()
            .eq(DistContractTemplate::getProviderCode, PROVIDER_CODE)
            .eq(StringUtils.isNotEmpty(enabled), DistContractTemplate::getEnabled, enabled)
            .orderByAsc(DistContractTemplate::getTemplateKey)
            .orderByAsc(DistContractTemplate::getApplicableCompanyType)
            .orderByAsc(DistContractTemplate::getId));
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(DistContractTemplateSaveDTO dto) {
        validate(dto);
        DistContractTemplate entity = dto.getId() == null
            ? new DistContractTemplate() : templateMapper.selectById(dto.getId());
        if (entity == null) {
            throw new ServiceException("企宗电子签映射不存在");
        }
        if (entity.getId() != null && StringUtils.isNotEmpty(entity.getProviderCode())
            && !PROVIDER_CODE.equals(entity.getProviderCode().trim())) {
            throw new ServiceException("历史非企宗电子签映射不能继续维护");
        }

        String templateKey = dto.getTemplateKey().trim();
        String companyType = normalize(dto.getApplicableCompanyType());
        String enabled = normalizeEnabled(dto.getEnabled());
        if ("1".equals(enabled)) {
            long duplicated = templateMapper.selectCount(new LambdaQueryWrapper<DistContractTemplate>()
                .eq(DistContractTemplate::getProviderCode, PROVIDER_CODE)
                .eq(DistContractTemplate::getTemplateKey, templateKey)
                .eq(companyType != null, DistContractTemplate::getApplicableCompanyType, companyType)
                .isNull(companyType == null, DistContractTemplate::getApplicableCompanyType)
                .eq(DistContractTemplate::getEnabled, "1")
                .ne(dto.getId() != null, DistContractTemplate::getId, dto.getId())
                .last("FOR UPDATE"));
            if (duplicated > 0) {
                throw new ServiceException("同一合同类型和代理级别只能启用一条企宗电子签映射");
            }
        }

        entity.setTemplateKey(templateKey);
        entity.setTemplateName(dto.getTemplateName().trim());
        entity.setTemplateCode(normalize(dto.getTemplateCode()));
        entity.setTemplateVersion(normalize(dto.getTemplateVersion()));
        entity.setOrganizationRoleKey(normalize(dto.getOrganizationRoleKey()));
        entity.setPersonRoleKey(normalize(dto.getPersonRoleKey()));
        entity.setCounterpartyOrganizationRoleKey(normalize(dto.getCounterpartyOrganizationRoleKey()));
        entity.setApplicableCompanyType(companyType);
        entity.setProviderCode(PROVIDER_CODE);
        entity.setEnabled(enabled);
        entity.setRemark(normalize(dto.getRemark()));
        entity.setUpdateBy(SecurityUtils.getUsername());
        if (entity.getId() == null) {
            entity.setCreateBy(SecurityUtils.getUsername());
            templateMapper.insert(entity);
        } else {
            templateMapper.updateById(entity);
        }

        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void setEnabled(Long id, boolean enabled) {
        DistContractTemplate entity = templateMapper.selectById(id);
        if (entity == null || !PROVIDER_CODE.equals(entity.getProviderCode())) {
            throw new ServiceException("企宗电子签映射不存在");
        }
        DistContractTemplateSaveDTO dto = toSaveDto(entity);
        dto.setEnabled(enabled ? "1" : "0");
        save(dto);
    }

    /**
     * 为新合同选择唯一启用映射并冻结。调用方传入业务主体，是因为区域经营协议以乙方代理级别
     * 选择模板，而企宗流程仍由合同中冻结的甲方企业身份发起。
     */
    public void freezeForNewRecord(DistContractSignRecord record, Long businessCompanyId) {
        if (record == null || record.getContractType() == null) {
            throw new ServiceException("合同类型不能为空，无法选择企宗电子签映射");
        }
        DistCompany businessCompany = businessCompanyId == null ? null : companyMapper.selectById(businessCompanyId);
        String companyType = businessCompany == null ? null : businessCompany.getCompanyType();
        assertRegionalCompanyType(record.getContractType(), companyType);
        if (StringUtils.isNotEmpty(record.getProviderCode())) {
            return;
        }
        DistContractTemplate mapping = requireEnabled(record.getContractType(), companyType);

        record.setProviderCode(PROVIDER_CODE);
        record.setTemplateCode(mapping.getTemplateCode());
        record.setTemplateVersion(mapping.getTemplateVersion());
        record.setOrganizationRoleKey(mapping.getOrganizationRoleKey());
        // 区域双企业协议沿用现有合同快照字段保存乙方角色键；新资格申请则保存个人角色键。
        boolean personalRegionApplicant = ContractType.isRegionalOperation(record.getContractType())
            && record.getBizType() == com.ruoyi.backend.enums.ContractBizType.REGION_PROMOTION_APPLICATION;
        String counterpartyRoleKey = ContractType.isRegionalOperation(record.getContractType())
            && !personalRegionApplicant && StringUtils.isNotEmpty(mapping.getCounterpartyOrganizationRoleKey())
            ? mapping.getCounterpartyOrganizationRoleKey() : mapping.getPersonRoleKey();
        record.setPersonRoleKey(counterpartyRoleKey);
        record.setElectronicSignChannelConfigId(null);
        record.setElectronicSignChannelVersion(null);
        record.setElectronicSignChannelSnapshot(mappingSnapshot(mapping));
    }

    public DistContractTemplate requireEnabled(ContractType contractType, String companyType) {
        String contractTypeCode = contractType.getValue();
        assertRegionalCompanyType(contractType, companyType);
        List<DistContractTemplate> candidates = templateMapper.selectList(
            new LambdaQueryWrapper<DistContractTemplate>()
                .eq(DistContractTemplate::getTemplateKey, contractTypeCode)
                .eq(DistContractTemplate::getProviderCode, PROVIDER_CODE)
                .eq(DistContractTemplate::getEnabled, "1"));

        List<DistContractTemplate> exact = candidates.stream()
            .filter(item -> Objects.equals(normalize(item.getApplicableCompanyType()), normalize(companyType)))
            .toList();
        List<DistContractTemplate> matched = exact.isEmpty()
            ? candidates.stream().filter(item -> normalize(item.getApplicableCompanyType()) == null).toList()
            : exact;
        if (matched.isEmpty()) {
            throw new ServiceException("缺少企宗电子签模板映射：" + mappingLabel(contractTypeCode, companyType));
        }
        if (matched.size() > 1) {
            throw new ServiceException("企宗电子签模板映射重复，请仅保留一条启用映射："
                + mappingLabel(contractTypeCode, companyType));
        }
        DistContractTemplate selected = matched.get(0);
        assertComplete(selected);
        return selected;
    }

    private void assertRegionalCompanyType(ContractType contractType, String companyType) {
        String contractTypeCode = contractType.getValue();
        String requiredType = REQUIRED_COMPANY_TYPE.get(contractTypeCode);
        if (requiredType != null && !requiredType.equals(normalize(companyType))) {
            throw new ServiceException(mappingLabel(contractTypeCode, requiredType)
                + "绑定主体类型错误：期望" + companyTypeLabel(requiredType)
                + "，当前为" + companyTypeLabel(companyType));
        }
    }

    private void validate(DistContractTemplateSaveDTO dto) {
        if (dto == null || !StringUtils.isNotEmpty(dto.getTemplateKey())) {
            throw new ServiceException("合同类型不能为空");
        }
        if (StringUtils.isNotEmpty(dto.getProviderCode())
            && !PROVIDER_CODE.equals(dto.getProviderCode().trim())) {
            throw new ServiceException("电子签模板映射供应商只能使用企宗电子签");
        }
        ContractType contractType = ContractType.getByValue(dto.getTemplateKey().trim());
        if (contractType == null) {
            throw new ServiceException("合同类型不受支持：" + dto.getTemplateKey());
        }
        String companyType = normalize(dto.getApplicableCompanyType());
        if (companyType != null && !COMPANY_TYPES.contains(companyType)) {
            throw new ServiceException("适用代理级别不受支持：" + companyType);
        }
        String requiredCompanyType = REQUIRED_COMPANY_TYPE.get(contractType.getValue());
        if (requiredCompanyType != null && !requiredCompanyType.equals(companyType)) {
            throw new ServiceException("该经营协议的适用代理级别必须为" + companyTypeLabel(requiredCompanyType));
        }
        if (!StringUtils.isNotEmpty(dto.getTemplateName())) {
            throw new ServiceException("映射名称不能为空");
        }
        if ("1".equals(normalizeEnabled(dto.getEnabled()))) {
            DistContractTemplate candidate = new DistContractTemplate();
            candidate.setTemplateName(dto.getTemplateName());
            candidate.setTemplateCode(dto.getTemplateCode());
            candidate.setTemplateVersion(dto.getTemplateVersion());
            candidate.setOrganizationRoleKey(dto.getOrganizationRoleKey());
            candidate.setPersonRoleKey(dto.getPersonRoleKey());
            candidate.setCounterpartyOrganizationRoleKey(dto.getCounterpartyOrganizationRoleKey());
            assertComplete(candidate);
        }
    }

    private void assertComplete(DistContractTemplate mapping) {
        if (!StringUtils.isNotEmpty(mapping.getTemplateCode())) {
            throw new ServiceException("企宗电子签映射缺少 TemplateId：" + mapping.getTemplateName());
        }
        if (!StringUtils.isNotEmpty(mapping.getTemplateVersion())) {
            throw new ServiceException("企宗电子签映射缺少模板版本：" + mapping.getTemplateName());
        }
        if (!StringUtils.isNotEmpty(mapping.getOrganizationRoleKey())) {
            throw new ServiceException("企宗电子签映射缺少企业角色键：" + mapping.getTemplateName());
        }
        if (!StringUtils.isNotEmpty(mapping.getPersonRoleKey())
            && !StringUtils.isNotEmpty(mapping.getCounterpartyOrganizationRoleKey())) {
            throw new ServiceException("企宗电子签映射缺少个人或乙方企业角色键：" + mapping.getTemplateName());
        }
    }

    private DistContractTemplateSaveDTO toSaveDto(DistContractTemplate entity) {
        DistContractTemplateSaveDTO dto = new DistContractTemplateSaveDTO();
        dto.setId(entity.getId());
        dto.setTemplateKey(entity.getTemplateKey());
        dto.setTemplateName(entity.getTemplateName());
        dto.setTemplateCode(entity.getTemplateCode());
        dto.setTemplateVersion(entity.getTemplateVersion());
        dto.setOrganizationRoleKey(entity.getOrganizationRoleKey());
        dto.setPersonRoleKey(entity.getPersonRoleKey());
        dto.setCounterpartyOrganizationRoleKey(entity.getCounterpartyOrganizationRoleKey());
        dto.setApplicableCompanyType(entity.getApplicableCompanyType());
        dto.setProviderCode(entity.getProviderCode());
        dto.setEnabled(entity.getEnabled());
        dto.setRemark(entity.getRemark());
        return dto;
    }

    private String mappingSnapshot(DistContractTemplate mapping) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("providerCode", PROVIDER_CODE);
        snapshot.put("source", "contract_template_mapping");
        snapshot.put("mappingId", mapping.getId());
        snapshot.put("contractType", mapping.getTemplateKey());
        snapshot.put("agentLevel", Objects.toString(mapping.getApplicableCompanyType(), ""));
        snapshot.put("templateId", mapping.getTemplateCode());
        snapshot.put("templateVersion", mapping.getTemplateVersion());
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new ServiceException("冻结企宗电子签模板映射失败");
        }
    }

    private String mappingLabel(String contractType, String companyType) {
        return contractType + (StringUtils.isEmpty(companyType) ? "" : "（" + companyTypeLabel(companyType) + "）");
    }

    private String companyTypeLabel(String companyType) {
        if (companyType == null) return "未绑定主体";
        return switch (companyType) {
            case "province" -> "省级代理";
            case "city" -> "市级代理";
            case "district" -> "区县级代理";
            case "group" -> "集团";
            case "store" -> "门店";
            default -> companyType;
        };
    }

    private String normalizeEnabled(String enabled) {
        if (StringUtils.isEmpty(enabled)) {
            return "1";
        }
        if (!"0".equals(enabled) && !"1".equals(enabled)) {
            throw new ServiceException("启用状态只能是 0 或 1");
        }
        return enabled;
    }

    private String normalize(String value) {
        return StringUtils.isNotEmpty(value) ? value.trim() : null;
    }
}
