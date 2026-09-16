package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.config.ContractSignProperties;
import com.ruoyi.backend.config.TencentEssProperties;
import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.entity.domain.DistContractFlowConfig;
import com.ruoyi.backend.entity.domain.DistContractFlowParticipant;
import com.ruoyi.backend.entity.domain.DistContractParticipant;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.ruoyi.backend.entity.dto.TencentEssTestContractCreateDTO;
import com.ruoyi.backend.entity.vo.ContractManageDetailVO;
import com.ruoyi.backend.enums.ContractBizType;
import com.ruoyi.backend.enums.ContractStatus;
import com.ruoyi.backend.enums.ContractType;
import com.ruoyi.backend.mapper.DistCompanyMapper;
import com.ruoyi.backend.mapper.DistContractParticipantMapper;
import com.ruoyi.backend.mapper.DistContractSignRecordMapper;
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

/** 管理员专用腾讯测试合同编排。测试记录使用独立业务标识，不进入代理正式生效链路。 */
@Service
@RequiredArgsConstructor
public class TencentEssTestContractService {
    private final ContractSignProperties contractSignProperties;
    private final TencentEssProperties tencentEssProperties;
    private final ElectronicSignChannelRoutingService channelRoutingService;
    private final ContractFlowConfigResolver flowConfigResolver;
    private final DistCompanyMapper companyMapper;
    private final DistContractSignRecordMapper contractMapper;
    private final DistContractParticipantMapper participantMapper;
    private final ElectronicSignProviderRegistry providerRegistry;
    private final ContractManagementService contractManagementService;
    private final ObjectMapper objectMapper;

    @Transactional(rollbackFor = Exception.class)
    public ContractManageDetailVO create(TencentEssTestContractCreateDTO dto) {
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
        record.setContractTitle("房一车科技区县级事业合伙人服务协议（腾讯测试）");
        record.setContractStatus(ContractStatus.PENDING_SIGN);
        record.setBizType(ContractBizType.TEST_ELECTRONIC_SIGN);
        record.setBizId(partyB.getId());
        record.setPartyACompanyId(partyA.getId());
        record.setPartyACompanyTenantId(partyA.getTencentOrganizationId());
        record.setPartyASealId(partyA.getTencentSealId());
        record.setPartyBCompanyId(partyB.getId());
        record.setPartyBCompanyTenantId(partyB.getTencentOrganizationId());
        record.setPartyBSealId(partyB.getTencentSealId());
        record.setCompanyId(partyA.getId());
        record.setCompanyTenantId(partyA.getTencentOrganizationId());
        record.setSealId(partyA.getTencentSealId());
        record.setPartyAName(companyName(partyA));
        record.setPartyBName(companyName(partyB));
        record.setSignerName(dto.getSignerName().trim());
        record.setSignerPhone(dto.getSignerMobile().trim());
        record.setSignerIdCardNo(dto.getSignerIdCardNo().trim());
        record.setProviderStatus("not_started");
        record.setArchiveStatus("waiting_signature");
        record.setSignChannel("admin_test");
        record.setCreateBy("admin:tencent-ess-test");
        freezeChannelAndValidateFlow(record);
        record.setContentSnapshot(snapshot(record, now));
        if (contractMapper.insert(record) != 1) throw new ServiceException("保存腾讯测试合同失败");

        List<DistContractParticipant> participants = createParticipants(record, dto, partyA, partyB);
        if (participants.size() != 3) throw new ServiceException("腾讯测试流程必须配置三方参与人");
        String flowId = providerRegistry.require("tencent_ess").createAndStartFlow(record, participants);
        record.setProviderFlowId(flowId);
        record.setProviderStatus(StringUtils.defaultIfBlank(record.getProviderStatus(), "signing"));
        record.setProviderStatusChangedAt(LocalDateTime.now());
        if (contractMapper.updateById(record) != 1) throw new ServiceException("保存腾讯测试流程编号失败");
        return contractManagementService.detail(record.getId());
    }

    private void assertTestEnvironment() {
        if (contractSignProperties.isProductionProfile()) throw new ServiceException("生产环境禁止创建腾讯测试合同");
        if (!contractSignProperties.isTestElectronicSignEnabled()) throw new ServiceException("腾讯测试合同开关未开启");
        if (!tencentEssProperties.isEnabled() || tencentEssProperties.isSimulationEnabled()
            || tencentEssProperties.isSimulationAllowed()) throw new ServiceException("腾讯真实测试渠道配置不完整或仍处于模拟模式");
        List<String> blockers = channelRoutingService.tencentReadinessBlockers();
        if (!blockers.isEmpty()) throw new ServiceException("腾讯测试渠道不可用：" + String.join("；", blockers));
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
        if (!"ready".equals(partyA.getTencentStatus()) || !"ready".equals(partyB.getTencentStatus())) throw new ServiceException("总公司和分公司必须通过腾讯主体联机校验");
        if (StringUtils.isBlank(partyA.getTencentOrganizationId()) || StringUtils.isBlank(partyB.getTencentOrganizationId())
            || StringUtils.isBlank(partyA.getTencentOperatorUserId()) || StringUtils.isBlank(partyB.getTencentOperatorUserId())
            || StringUtils.isBlank(partyA.getTencentSealId()) || StringUtils.isBlank(partyB.getTencentSealId())
            || StringUtils.isBlank(partyA.getTencentSignerName()) || StringUtils.isBlank(partyB.getTencentSignerName())
            || StringUtils.isBlank(partyA.getTencentSignerMobile()) || StringUtils.isBlank(partyB.getTencentSignerMobile())) {
            throw new ServiceException("总公司和分公司腾讯组织、经办人、企业签署人或印章配置不完整");
        }
        Long parent = partyB.getParentId();
        boolean belongs = false;
        for (int i = 0; i < 12 && parent != null; i++) {
            if (partyA.getId().equals(parent)) { belongs = true; break; }
            DistCompany ancestor = companyMapper.selectById(parent);
            parent = ancestor == null ? null : ancestor.getParentId();
        }
        if (!belongs) throw new ServiceException("分公司不隶属于指定总公司");
    }

    private void freezeChannelAndValidateFlow(DistContractSignRecord record) {
        channelRoutingService.freezeForNewRecord(record, record.getPartyBCompanyId());
        if (!"tencent_ess".equals(record.getProviderCode()) || record.getFlowConfigId() == null) throw new ServiceException("未选中腾讯测试渠道");
        List<DistContractFlowParticipant> rules = flowConfigResolver.participants(record.getFlowConfigId());
        Map<String, DistContractFlowParticipant> byRole = new LinkedHashMap<>();
        for (DistContractFlowParticipant rule : rules) byRole.put(rule.getParticipantRole(), rule);
        if (!byRole.keySet().containsAll(List.of("party_a_company", "party_b_company", "district_partner"))) throw new ServiceException("已发布流程必须配置总公司、分公司和个人三方");
        DistContractFlowConfig flow = flowConfigResolver.requireFrozenFlowConfig(record);
        if (!ContractBizType.TEST_ELECTRONIC_SIGN.getValue().equals(flow.getMatchBizType())) {
            throw new ServiceException("腾讯测试流程必须明确匹配 test_electronic_sign 业务类型");
        }
        if (!Boolean.FALSE.equals(flow.getUnordered())) throw new ServiceException("腾讯测试流程必须使用有序签署");
        if (byRole.get("party_a_company").getSignOrder() != 1 || byRole.get("party_b_company").getSignOrder() != 1 || byRole.get("district_partner").getSignOrder() != 2) throw new ServiceException("腾讯测试流程签署顺序必须为1、1、2");
        record.setOrganizationRecipientId(byRole.get("party_a_company").getRecipientId());
        record.setPersonRecipientId(byRole.get("district_partner").getRecipientId());
    }

    private List<DistContractParticipant> createParticipants(DistContractSignRecord record, TencentEssTestContractCreateDTO dto, DistCompany partyA, DistCompany partyB) {
        List<DistContractParticipant> result = new ArrayList<>();
        for (DistContractFlowParticipant rule : flowConfigResolver.participants(record.getFlowConfigId())) {
            DistContractParticipant participant = new DistContractParticipant();
            participant.setContractRecordId(record.getId());
            participant.setParticipantRole(rule.getParticipantRole());
            participant.setParticipantType(rule.getParticipantType());
            participant.setProviderParticipantId(rule.getRecipientId());
            participant.setSignOrder(rule.getSignOrder());
            participant.setSignStatus("pending");
            participant.setCreateTime(LocalDateTime.now());
            participant.setUpdateTime(LocalDateTime.now());
            if ("party_a_company".equals(rule.getParticipantRole())) { participant.setOrganizationId(partyA.getId()); participant.setParticipantName(companyName(partyA)); }
            else if ("party_b_company".equals(rule.getParticipantRole())) { participant.setOrganizationId(partyB.getId()); participant.setParticipantName(companyName(partyB)); }
            else if ("district_partner".equals(rule.getParticipantRole())) { participant.setParticipantName(dto.getSignerName().trim()); participant.setParticipantMobile(dto.getSignerMobile().trim()); participant.setParticipantIdCardNo(dto.getSignerIdCardNo().trim()); }
            else throw new ServiceException("测试流程包含未知参与方角色：" + rule.getParticipantRole());
            participantMapper.insert(participant);
            result.add(participant);
        }
        return result;
    }

    private String snapshot(DistContractSignRecord record, LocalDateTime createdAt) {
        try {
            Map<String, Object> fields = new LinkedHashMap<>();
            fields.put("partyAName", record.getPartyAName()); fields.put("partyBName", record.getPartyBName());
            fields.put("signerName", record.getSignerName()); fields.put("signerPhone", record.getSignerPhone());
            fields.put("contractNo", record.getContractNo()); fields.put("testCreatedDate", createdAt.toLocalDate().toString());
            return objectMapper.writeValueAsString(fields);
        } catch (Exception e) { throw new ServiceException("生成腾讯测试合同字段快照失败"); }
    }

    private String companyName(DistCompany company) {
        return StringUtils.defaultIfBlank(company.getTencentOrganizationName(), company.getCompanyName());
    }
}
