package com.ruoyi.extend.qizong.service;

import com.ruoyi.server.provider.contract.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.config.ContractSignProperties;
import com.ruoyi.extend.qizong.config.QizongProperties;
import com.ruoyi.server.entity.domain.DistCompany;
import com.ruoyi.server.entity.domain.DistContractParticipant;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.server.entity.domain.DistContractTemplate;
import com.ruoyi.server.entity.domain.DistContractTemplateFieldMapping;
import com.ruoyi.extend.qizong.entity.QizongTestContractCreateDTO;
import com.ruoyi.server.entity.vo.ContractManageDetailVO;
import com.ruoyi.server.enums.ContractBizType;
import com.ruoyi.server.enums.ContractStatus;
import com.ruoyi.server.enums.ContractType;
import com.ruoyi.server.mapper.DistCompanyMapper;
import com.ruoyi.server.mapper.DistContractParticipantMapper;
import com.ruoyi.server.mapper.DistContractSignRecordMapper;
import com.ruoyi.server.mapper.DistContractTemplateMapper;
import com.ruoyi.server.mapper.DistContractTemplateFieldMappingMapper;
import com.ruoyi.extend.qizong.service.impl.QizongContractMappingFingerprint;
import com.ruoyi.server.service.ContractManagementService;
import com.ruoyi.server.provider.contract.ElectronicSignProviderRegistry;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.uuid.IdUtils;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 管理员专用企宗电子签测试合同编排。测试记录使用独立业务标识，不进入代理正式生效链路。 */
@Service
@RequiredArgsConstructor
public class QizongTestContractService {
    private final ContractSignProperties contractSignProperties;
    private final QizongProperties qizongProperties;
    private final DistCompanyMapper companyMapper;
    private final DistContractSignRecordMapper contractMapper;
    private final DistContractParticipantMapper participantMapper;
    private final DistContractTemplateMapper templateMapper;
    private final DistContractTemplateFieldMappingMapper templateFieldMappingMapper;
    private final ElectronicSignProviderRegistry providerRegistry;
    private final ContractManagementService contractManagementService;
    private final ObjectMapper objectMapper;

    @Transactional(rollbackFor = Exception.class)
    public ContractManageDetailVO create(QizongTestContractCreateDTO dto) {
        assertTestEnvironment();
        DistCompany partyA = requireCompany(dto.getPartyACompanyId(), "总公司");
        DistCompany partyB = requireCompany(dto.getPartyBCompanyId(), "分公司");
        validateCompanies(partyA, partyB);
        DistContractSignRecord existing = contractMapper.selectOne(new LambdaQueryWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getContractType, ContractType.REGION_OPERATION)
            .eq(DistContractSignRecord::getBizType, ContractBizType.TEST_ELECTRONIC_SIGN)
            .eq(DistContractSignRecord::getBizId, partyB.getId())
            .eq(DistContractSignRecord::getContractStatus, ContractStatus.PENDING_SIGN)
            .last("LIMIT 1"));
        if (existing != null) return contractManagementService.detail(existing.getId());

        LocalDateTime now = LocalDateTime.now();
        DistContractSignRecord record = new DistContractSignRecord();
        record.setContractNo("TE" + IdUtils.fastSimpleUUID().substring(0, 20).toUpperCase());
        record.setContractType(ContractType.REGION_OPERATION);
        record.setContractTitle("房一车科技区县级事业合伙人服务协议（企宗测试）");
        record.setContractStatus(ContractStatus.PENDING_SIGN);
        record.setBizType(ContractBizType.TEST_ELECTRONIC_SIGN);
        record.setBizId(partyB.getId());
        record.setPartyACompanyId(partyA.getId());
        record.setPartyACompanyTenantId(partyA.getQizongOrganizationOpenId());
        record.setPartyASealId(partyA.getQizongSealId());
        record.setPartyBCompanyId(partyB.getId());
        record.setPartyBCompanyTenantId(partyB.getQizongOrganizationOpenId());
        record.setPartyBSealId(partyB.getQizongSealId());
        record.setCompanyId(partyA.getId());
        record.setCompanyTenantId(partyA.getQizongOrganizationOpenId());
        record.setSealId(partyA.getQizongSealId());
        record.setPartyAName(companyName(partyA));
        record.setPartyBName(companyName(partyB));
        record.setSignerName(dto.getSignerName().trim());
        record.setSignerPhone(dto.getSignerMobile().trim());
        record.setSignerIdCardNo(dto.getSignerIdCardNo().trim());
        record.setProviderStatus("not_started");
        record.setArchiveStatus("waiting_signature");
        record.setSignChannel("admin_test");
        record.setCreateBy("admin:qizong-test");
        DistContractTemplate template = freezeDirectTemplate(record);
        record.setContentSnapshot(snapshot(record, now));
        if (contractMapper.insert(record) != 1) throw new ServiceException("保存企宗测试合同失败");

        List<DistContractParticipant> participants = createParticipants(record, dto, partyA, partyB, template);
        if (participants.size() != 3) throw new ServiceException("企宗测试流程必须配置三方参与人");
        String flowId = providerRegistry.require("qizong").createAndStartFlow(record, participants);
        record.setProviderFlowId(flowId);
        record.setProviderStatus(StringUtils.defaultIfBlank(record.getProviderStatus(), "signing"));
        record.setProviderStatusChangedAt(LocalDateTime.now());
        if (contractMapper.updateById(record) != 1) throw new ServiceException("保存企宗测试流程编号失败");
        return contractManagementService.detail(record.getId());
    }

    private void assertTestEnvironment() {
        if (contractSignProperties.isProductionProfile()) throw new ServiceException("生产环境禁止创建企宗测试合同");
        if (!contractSignProperties.isTestElectronicSignEnabled()) throw new ServiceException("企宗测试合同开关未开启");
        if (!qizongProperties.isEnabled() || qizongProperties.isSimulationEnabled()
            || qizongProperties.isSimulationAllowed()) throw new ServiceException("企宗真实测试渠道配置不完整或仍处于模拟模式");
    }

    private DistCompany requireCompany(Long id, String label) {
        DistCompany company = id == null ? null : companyMapper.selectById(id);
        if (company == null) throw new ServiceException(label + "主体不存在");
        return company;
    }

    private void validateCompanies(DistCompany partyA, DistCompany partyB) {
        if (!"group".equals(partyA.getCompanyType())) throw new ServiceException("甲方必须是集团主体");
        if (!"district".equals(partyB.getCompanyType())) throw new ServiceException("乙方必须是区县分公司主体");
        if (!"0".equals(partyA.getStatus()) || !"0".equals(partyB.getStatus())) throw new ServiceException("总公司和分公司必须处于启用状态");
        if (!"ready".equals(partyA.getQizongStatus()) || !"ready".equals(partyB.getQizongStatus())) throw new ServiceException("总公司和分公司必须通过企宗主体联机校验");
        if (StringUtils.isBlank(partyA.getQizongOrganizationOpenId()) || StringUtils.isBlank(partyB.getQizongOrganizationOpenId())
            || StringUtils.isBlank(partyA.getQizongOperatorOpenId()) || StringUtils.isBlank(partyB.getQizongOperatorOpenId())
            || StringUtils.isBlank(partyA.getQizongSealId()) || StringUtils.isBlank(partyB.getQizongSealId())) throw new ServiceException("总公司和分公司企宗组织、经办人或印章配置不完整");
        Long parent = partyB.getParentId();
        boolean belongs = false;
        for (int i = 0; i < 12 && parent != null; i++) {
            if (partyA.getId().equals(parent)) { belongs = true; break; }
            DistCompany ancestor = companyMapper.selectById(parent);
            parent = ancestor == null ? null : ancestor.getParentId();
        }
        if (!belongs) throw new ServiceException("分公司不隶属于指定总公司");
    }

    /** 测试合同也只读取公司×企宗模板映射，不再要求本地流程或渠道配置。 */
    private DistContractTemplate freezeDirectTemplate(DistContractSignRecord record) {
        DistContractTemplate template = templateMapper.selectList(new LambdaQueryWrapper<DistContractTemplate>()
            .eq(DistContractTemplate::getTemplateKey, "district_operation")
            .eq(DistContractTemplate::getProviderCode, "qizong")
            .eq(DistContractTemplate::getEnabled, "1")
            .and(wrapper -> wrapper.isNull(DistContractTemplate::getApplicableCompanyType)
                .or().eq(DistContractTemplate::getApplicableCompanyType, "district"))
            .orderByAsc(DistContractTemplate::getId)).stream()
            .filter(item -> StringUtils.isBlank(item.getApplicableCompanyType())
                || "district".equals(item.getApplicableCompanyType()))
            .findFirst().orElse(null);
        if (template == null) throw new ServiceException("尚未配置启用的 district_operation 企宗模板");
        if (StringUtils.isBlank(template.getTemplateCode()) || StringUtils.isBlank(template.getTemplateVersion())
            || StringUtils.isBlank(template.getOrganizationRoleKey())
            || StringUtils.isBlank(template.getCounterpartyOrganizationRoleKey())
            || StringUtils.isBlank(template.getPersonRoleKey())) {
            throw new ServiceException("district_operation 模板必须配置模板 ID、版本及三方角色键");
        }
        List<DistContractTemplateFieldMapping> mappings = templateFieldMappingMapper.selectList(
            new LambdaQueryWrapper<DistContractTemplateFieldMapping>()
                .eq(DistContractTemplateFieldMapping::getTemplateId, template.getId())
                .orderByAsc(DistContractTemplateFieldMapping::getId));
        record.setProviderCode("qizong");
        record.setElectronicSignChannelConfigId(null);
        record.setElectronicSignChannelVersion(0);
        record.setElectronicSignChannelSnapshot("{\"providerCode\":\"qizong\",\"source\":\"company_template_mapping\"}");
        record.setTemplateId(template.getId());
        record.setTemplateCode(template.getTemplateCode());
        record.setTemplateVersion(template.getTemplateVersion());
        record.setOrganizationRoleKey(template.getOrganizationRoleKey());
        record.setCounterpartyOrganizationRoleKey(template.getCounterpartyOrganizationRoleKey());
        record.setPersonRoleKey(template.getPersonRoleKey());
        record.setTemplateFingerprint(QizongContractMappingFingerprint.template(template, mappings));
        try {
            record.setTemplateFieldMappingSnapshot(objectMapper.writeValueAsString(mappings));
        } catch (Exception exception) {
            throw new ServiceException("冻结企宗测试模板字段映射失败");
        }
        return template;
    }

    private List<DistContractParticipant> createParticipants(DistContractSignRecord record, QizongTestContractCreateDTO dto, DistCompany partyA, DistCompany partyB, DistContractTemplate template) {
        List<DistContractParticipant> result = new ArrayList<>();
        result.add(insertParticipant(record, "party_a_company", "organization", template.getOrganizationRoleKey(),
            partyA.getId(), companyName(partyA), null, null, 1));
        result.add(insertParticipant(record, "party_b_company", "organization", template.getCounterpartyOrganizationRoleKey(),
            partyB.getId(), companyName(partyB), null, null, 1));
        result.add(insertParticipant(record, "district_partner", "person", template.getPersonRoleKey(),
            null, dto.getSignerName().trim(), dto.getSignerMobile().trim(), dto.getSignerIdCardNo().trim(), 2));
        return result;
    }

    private DistContractParticipant insertParticipant(DistContractSignRecord record, String role, String type,
                                                       String roleKey, Long organizationId, String name,
                                                       String mobile, String idCard, int signOrder) {
        DistContractParticipant participant = new DistContractParticipant();
        participant.setContractRecordId(record.getId());
        participant.setParticipantRole(role);
        participant.setParticipantType(type);
        participant.setProviderParticipantId(roleKey);
        participant.setOrganizationId(organizationId);
        participant.setParticipantName(name);
        participant.setParticipantMobile(mobile);
        participant.setParticipantIdCardNo(idCard);
        participant.setSignOrder(signOrder);
        participant.setSignStatus("pending");
        participant.setCreateTime(LocalDateTime.now());
        participant.setUpdateTime(LocalDateTime.now());
        participantMapper.insert(participant);
        return participant;
    }

    private String snapshot(DistContractSignRecord record, LocalDateTime createdAt) {
        try {
            Map<String, Object> fields = new LinkedHashMap<>();
            fields.put("partyAName", record.getPartyAName()); fields.put("partyBName", record.getPartyBName());
            fields.put("signerName", record.getSignerName()); fields.put("signerPhone", record.getSignerPhone());
            fields.put("contractNo", record.getContractNo()); fields.put("testCreatedDate", createdAt.toLocalDate().toString());
            return objectMapper.writeValueAsString(fields);
        } catch (Exception e) { throw new ServiceException("生成企宗测试合同字段快照失败"); }
    }

    private String companyName(DistCompany company) {
        return StringUtils.defaultIfBlank(company.getQizongOrganizationName(), company.getCompanyName());
    }
}
