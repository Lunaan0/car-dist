package com.ruoyi.backend.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.config.TencentEssProperties;
import com.ruoyi.backend.entity.domain.DistContractParticipant;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.entity.domain.DistContractTemplate;
import com.ruoyi.backend.entity.dto.ElectronicContractCallbackDTO;
import com.ruoyi.backend.mapper.DistCompanyMapper;
import com.ruoyi.backend.service.ElectronicSignProvider;
import com.ruoyi.backend.service.ElectronicSignFlowCreationException;
import com.ruoyi.common.exception.ServiceException;
import com.tencentcloudapi.common.AbstractModel;
import com.tencentcloudapi.common.Credential;
import com.tencentcloudapi.common.exception.TencentCloudSDKException;
import com.tencentcloudapi.ess.v20201111.EssClient;
import com.tencentcloudapi.ess.v20201111.models.CreateDocumentRequest;
import com.tencentcloudapi.ess.v20201111.models.CreateDocumentResponse;
import com.tencentcloudapi.ess.v20201111.models.CreateFlowRequest;
import com.tencentcloudapi.ess.v20201111.models.CreateFlowResponse;
import com.tencentcloudapi.ess.v20201111.models.CreateFlowSignUrlRequest;
import com.tencentcloudapi.ess.v20201111.models.CreateFlowSignUrlResponse;
import com.tencentcloudapi.ess.v20201111.models.DescribeFileUrlsRequest;
import com.tencentcloudapi.ess.v20201111.models.DescribeFileUrlsResponse;
import com.tencentcloudapi.ess.v20201111.models.DescribeFlowTemplatesRequest;
import com.tencentcloudapi.ess.v20201111.models.DescribeFlowTemplatesResponse;
import com.tencentcloudapi.ess.v20201111.models.DescribeOrganizationSealsRequest;
import com.tencentcloudapi.ess.v20201111.models.DescribeOrganizationSealsResponse;
import com.tencentcloudapi.ess.v20201111.models.StartFlowRequest;
import com.tencentcloudapi.ess.v20201111.models.TemplateInfo;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 腾讯 ESS 模板流程适配器。
 *
 * <p>App 侧永不接触云端凭证，仅获取为已认证合同参与方生成的短期 H5 URL；
 * 回调校验使用原始请求体逐字节比对。</p>
 */
@org.springframework.stereotype.Service
public class TencentEssElectronicSignProvider implements ElectronicSignProvider {
    private final TencentEssProperties properties;
    private final ObjectMapper objectMapper;
    private final DistCompanyMapper companyMapper;

    public TencentEssElectronicSignProvider(TencentEssProperties properties, ObjectMapper objectMapper,
                                            DistCompanyMapper companyMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.companyMapper = companyMapper;
    }

    @Override
    public String providerCode() {
        return "tencent_ess";
    }

    /**
     * 后台显式联机校验。企业主体只有通过腾讯接口确认印章、模板参与方和签署控件均可用后，
     * 才能由业务服务标记为 ready；本方法不修改数据库状态。
     */
    public void verifyCompanyConfiguration(DistCompany company, List<DistContractTemplate> templates) {
        EnterpriseContext enterprise = resolveEnterprise(company);
        requireConfigured(enterprise);
        if (firstText(enterprise.organizationSignerName()) == null
            || firstText(enterprise.organizationSignerMobile()) == null
            || firstText(enterprise.defaultSealId()) == null) {
            throw new ServiceException("腾讯电子签企业签署人、手机号或印章 ID 配置不完整");
        }
        try {
            verifyEnterpriseSeal(enterprise);
            Map<String, TemplateInfo> remoteTemplates = loadRemoteTemplates(enterprise);
            for (DistContractTemplate local : templates) {
                verifyTemplate(local, remoteTemplates.get(local.getTemplateCode()));
            }
        } catch (ServiceException exception) {
            throw exception;
        } catch (TencentCloudSDKException exception) {
            throw new ServiceException("腾讯电子签联机校验失败：" + exception.getMessage());
        } catch (Exception exception) {
            throw new ServiceException("构造腾讯电子签校验请求失败：" + exception.getMessage());
        }
    }

    @Override
    public String createAndStartFlow(DistContractSignRecord record, List<DistContractParticipant> participants) {
        EnterpriseContext enterprise = resolveEnterprise(record);
        requireConfigured(enterprise);
        String templateId = firstText(record.getTemplateCode());
        if (templateId == null) {
            throw new ServiceException("当前合同类型尚未配置腾讯电子签模板");
        }
        String createdFlowId = null;
        try {
            verifyEnterpriseSeal(enterprise);
            verifyFrozenTemplate(record, enterprise);
            Map<String, Object> createBody = new LinkedHashMap<>();
            createBody.put("Operator", operator(enterprise));
            createBody.put("FlowName", record.getContractTitle());
            createBody.put("FlowType", record.getContractType().getValue());
            createBody.put("DeadLine", Instant.now().plusSeconds(30L * 24 * 3600).getEpochSecond());
            createBody.put("Unordered", Boolean.TRUE);
            createBody.put("UserData", Base64.getEncoder().encodeToString(
                ("contractRecordId=" + record.getId()).getBytes(StandardCharsets.UTF_8)));
            createBody.put("Approvers", buildApprovers(record, participants, enterprise));
            CreateFlowRequest createRequest = AbstractModel.fromJsonString(
                objectMapper.writeValueAsString(createBody), CreateFlowRequest.class);
            CreateFlowResponse created = client(enterprise).CreateFlow(createRequest);
            createdFlowId = created.getFlowId();
            if (firstText(createdFlowId) == null) {
                throw new ServiceException("腾讯电子签创建流程后未返回流程编号");
            }

            Map<String, Object> documentBody = new LinkedHashMap<>();
            documentBody.put("Operator", operator(enterprise));
            documentBody.put("FlowId", created.getFlowId());
            documentBody.put("TemplateId", templateId);
            documentBody.put("FileNames", List.of(record.getContractTitle()));
            List<Map<String, Object>> formFields = buildTemplateFields(record);
            if (!formFields.isEmpty()) {
                // ComponentName 必须与已上传 ESS 模板中配置的字段名保持一致。
                documentBody.put("FormFields", formFields);
            }
            CreateDocumentRequest documentRequest = AbstractModel.fromJsonString(
                objectMapper.writeValueAsString(documentBody), CreateDocumentRequest.class);
            CreateDocumentResponse ignored = client(enterprise).CreateDocument(documentRequest);

            StartFlowRequest startRequest = AbstractModel.fromJsonString(
                objectMapper.writeValueAsString(Map.of(
                    "Operator", operator(enterprise),
                    "FlowId", created.getFlowId()
                )), StartFlowRequest.class);
            client(enterprise).StartFlow(startRequest);
            return createdFlowId;
        } catch (TencentCloudSDKException exception) {
            throw new ElectronicSignFlowCreationException(
                "腾讯电子签创建合同流程失败：" + exception.getMessage(), createdFlowId, exception);
        } catch (Exception exception) {
            throw new ElectronicSignFlowCreationException(
                "构造腾讯电子签合同请求失败：" + exception.getMessage(), createdFlowId, exception);
        }
    }

    @Override
    public String createSignUrl(DistContractSignRecord record, DistContractParticipant participant) {
        EnterpriseContext enterprise = resolveEnterprise(record);
        requireConfigured(enterprise);
        try {
            Map<String, Object> approver = buildApprover(record, participant, enterprise);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("Operator", operator(enterprise));
            body.put("FlowId", record.getProviderFlowId());
            body.put("FlowApproverInfos", List.of(approver));
            body.put("ExpiredOn", Instant.now().plusSeconds(normalizeExpireSeconds()).getEpochSecond());
            if (firstText(properties.getAppJumpUrl()) != null) {
                body.put("JumpUrl", properties.getAppJumpUrl());
            }
            CreateFlowSignUrlRequest request = AbstractModel.fromJsonString(
                objectMapper.writeValueAsString(body), CreateFlowSignUrlRequest.class);
            CreateFlowSignUrlResponse response = client(enterprise).CreateFlowSignUrl(request);
            if (response.getFlowApproverUrlInfos() == null || response.getFlowApproverUrlInfos().length == 0) {
                throw new ServiceException("腾讯电子签未返回签署地址");
            }
            return response.getFlowApproverUrlInfos()[0].getSignUrl();
        } catch (TencentCloudSDKException exception) {
            throw new ServiceException("腾讯电子签生成签署地址失败：" + exception.getMessage());
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ServiceException("构造腾讯电子签签署地址请求失败：" + exception.getMessage());
        }
    }

    @Override
    public ElectronicContractCallbackDTO verifyAndDecodeCallback(String rawBody, String contentSignature) {
        // TODO(真实腾讯电子签): 上线前使用腾讯官方回调样例联调验签、解密、重放和完成态字段映射，并保留原始报文审计。
        verifySignature(rawBody, contentSignature);
        try {
            JsonNode envelope = objectMapper.readTree(rawBody);
            String clearBody = envelope.hasNonNull("encrypt")
                ? decrypt(envelope.get("encrypt").asText()) : rawBody;
            JsonNode root = objectMapper.readTree(clearBody);
            JsonNode data = root.path("MsgData");
            ElectronicContractCallbackDTO callback = new ElectronicContractCallbackDTO();
            callback.setEventType(text(root, "MsgType"));
            callback.setFlowId(firstText(text(data, "FlowId"), text(root, "FlowId")));
            callback.setFlowStatus(firstText(text(data, "FlowStatus"),
                text(data, "FlowCallbackStatus"), text(root, "FlowStatus")));
            callback.setParticipantId(firstText(text(data, "RecipientId"), text(data, "ApproverId")));
            callback.setParticipantRole(text(data, "CustomApproverTag"));
            callback.setParticipantStatus(firstText(text(data, "ApproverStatus"), text(data, "Status")));
            callback.setSignedFileUrl(firstText(text(data, "SignedFileUrl"), text(data, "FileUrl")));
            callback.setEvidenceUrl(firstText(text(data, "EvidenceUrl"), text(data, "EvidenceReportUrl")));
            Long occurredAt = number(data, "OperateTime");
            if (occurredAt == null) {
                occurredAt = number(root, "CreateTime");
            }
            if (occurredAt == null) {
                throw new ServiceException("腾讯电子签回调缺少业务时间");
            }
            validateCallbackTime(occurredAt);
            callback.setOccurredAt(occurredAt);
            if (firstText(callback.getFlowId()) == null) {
                throw new ServiceException("腾讯电子签回调缺少流程编号");
            }
            return callback;
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ServiceException("解析腾讯电子签回调失败：" + exception.getMessage());
        }
    }

    @Override
    public String getCompletedContractUrl(DistContractSignRecord record) {
        EnterpriseContext enterprise = resolveEnterprise(record);
        requireConfigured(enterprise);
        try {
            DescribeFileUrlsRequest request = AbstractModel.fromJsonString(
                objectMapper.writeValueAsString(Map.of(
                    "Operator", operator(enterprise),
                    "BusinessType", "FLOW",
                    "BusinessIds", List.of(record.getProviderFlowId())
                )), DescribeFileUrlsRequest.class);
            DescribeFileUrlsResponse response = client(enterprise).DescribeFileUrls(request);
            if (response.getFileUrls() == null || response.getFileUrls().length == 0) {
                return null;
            }
            return response.getFileUrls()[0].getUrl();
        } catch (Exception exception) {
            throw new ServiceException("腾讯电子签合同归档文件尚未就绪：" + exception.getMessage());
        }
    }

    private List<Map<String, Object>> buildApprovers(DistContractSignRecord record,
                                                      List<DistContractParticipant> participants,
                                                      EnterpriseContext enterprise) {
        List<Map<String, Object>> result = new ArrayList<>();
        participants.stream().sorted(java.util.Comparator.comparing(
            DistContractParticipant::getSignOrder, java.util.Comparator.nullsLast(Integer::compareTo)))
            .forEach(participant -> result.add(buildApprover(record, participant, enterprise)));
        return result;
    }

    private List<Map<String, Object>> buildTemplateFields(DistContractSignRecord record) {
        if (firstText(record.getContentSnapshot()) == null) {
            return List.of();
        }
        try {
            JsonNode root = objectMapper.readTree(record.getContentSnapshot());
            List<Map<String, Object>> fields = new ArrayList<>();
            root.fields().forEachRemaining(entry -> {
                JsonNode value = entry.getValue();
                if (value != null && !value.isNull() && !value.isContainerNode()) {
                    fields.add(Map.of(
                        "ComponentName", entry.getKey(),
                        "ComponentValue", value.asText()
                    ));
                }
            });
            return fields;
        } catch (Exception exception) {
            throw new ServiceException("合同模板字段快照格式无效");
        }
    }

    private Map<String, Object> buildApprover(DistContractSignRecord record,
                                               DistContractParticipant participant,
                                               EnterpriseContext enterprise) {
        Map<String, Object> approver = new LinkedHashMap<>();
        String recipientId = firstText(participant.getProviderParticipantId());
        if (recipientId == null) {
            throw new ServiceException("合同未冻结腾讯模板参与方 ID，请维护模板后重新生成合同");
        }
        approver.put("RecipientId", recipientId);
        if ("organization".equals(participant.getParticipantType())) {
            EnterpriseContext signingEnterprise = enterprise;
            if (participant.getOrganizationId() != null) {
                DistCompany participantCompany = companyMapper.selectById(participant.getOrganizationId());
                signingEnterprise = resolveEnterprise(participantCompany);
            }
            if (firstText(signingEnterprise.organizationSignerName()) == null
                || firstText(signingEnterprise.organizationSignerMobile()) == null
                || firstText(signingEnterprise.defaultSealId()) == null) {
                throw new ServiceException("合同主体未配置腾讯电子签企业签署人或印章，主体编号："
                    + signingEnterprise.code());
            }
            // TODO(真实腾讯电子签): 根据腾讯控制台最终方案区分企业手签与静默签章，不能长期对双方统一写死为手签类型 0。
            approver.put("ApproverType", 0);
            approver.put("OrganizationName", firstText(participant.getParticipantName(),
                signingEnterprise.organizationName()));
            approver.put("ApproverName", signingEnterprise.organizationSignerName());
            approver.put("ApproverMobile", signingEnterprise.organizationSignerMobile());
        } else {
            approver.put("ApproverType", 1);
            approver.put("ApproverName", firstText(participant.getParticipantName(),
                record.getSignerName()));
            approver.put("ApproverMobile", firstText(participant.getParticipantMobile(),
                record.getSignerPhone()));
            String idCardNo = firstText(participant.getParticipantIdCardNo(),
                record.getSignerIdCardNo());
            if (idCardNo != null) {
                approver.put("ApproverIdCardNumber", idCardNo);
            }
        }
        // TODO(真实腾讯电子签): 若甲方仍为人工签署，应配置腾讯通知或由本系统分别生成双方签署链接；NONE 不会触达甲方经办人。
        approver.put("NotifyType", "NONE");
        approver.put("CustomApproverTag", participant.getParticipantRole());
        return approver;
    }

    /**
     * FlowCreateApprover 本身没有 SealId 字段。签章控件位置由腾讯模板维护，这里在创建流程前
     * 查询并确认合同冻结的印章确实属于当前企业，避免后台误填其他企业的印章 ID。
     */
    private void verifyEnterpriseSeal(EnterpriseContext enterprise) throws Exception {
        DescribeOrganizationSealsRequest request = AbstractModel.fromJsonString(
            objectMapper.writeValueAsString(Map.of(
                "Operator", operator(enterprise),
                "SealId", enterprise.defaultSealId(),
                "Limit", 20L,
                "Offset", 0L
            )), DescribeOrganizationSealsRequest.class);
        DescribeOrganizationSealsResponse response = client(enterprise).DescribeOrganizationSeals(request);
        boolean matched = response.getSeals() != null && java.util.Arrays.stream(response.getSeals())
            .anyMatch(seal -> enterprise.defaultSealId().equals(seal.getSealId()));
        if (!matched) {
            throw new ServiceException("配置的腾讯电子签印章不属于当前企业主体，主体编号：" + enterprise.code());
        }
    }

    private Map<String, TemplateInfo> loadRemoteTemplates(EnterpriseContext enterprise) throws Exception {
        Map<String, TemplateInfo> result = new HashMap<>();
        long offset = 0L;
        final long limit = 100L;
        for (int page = 0; page < 20; page++) {
            DescribeFlowTemplatesRequest request = AbstractModel.fromJsonString(
                objectMapper.writeValueAsString(Map.of(
                    "Operator", operator(enterprise),
                    "Offset", offset,
                    "Limit", limit
                )), DescribeFlowTemplatesRequest.class);
            DescribeFlowTemplatesResponse response = client(enterprise).DescribeFlowTemplates(request);
            TemplateInfo[] items = response.getTemplates();
            if (items != null) {
                for (TemplateInfo item : items) {
                    if (item != null && firstText(item.getTemplateId()) != null) {
                        result.put(item.getTemplateId(), item);
                    }
                }
            }
            offset += items == null ? 0 : items.length;
            if (items == null || items.length == 0 || response.getTotalCount() == null
                || offset >= response.getTotalCount()) {
                return result;
            }
        }
        throw new ServiceException("腾讯电子签模板数量超过联机校验上限，请清理无效模板后重试");
    }

    private void verifyTemplate(DistContractTemplate local, TemplateInfo remote) {
        String templateName = firstText(local.getTemplateName(), local.getTemplateKey());
        boolean doubleEnterprise = firstText(local.getCounterpartyOrganizationRecipientId()) != null;
        String counterpartyRecipientId = doubleEnterprise
            ? local.getCounterpartyOrganizationRecipientId() : local.getPersonRecipientId();
        if (firstText(local.getTemplateCode()) == null
            || firstText(local.getTemplateVersion()) == null
            || firstText(local.getOrganizationRecipientId()) == null
            || firstText(counterpartyRecipientId) == null) {
            throw new ServiceException("后台模板 ID、版本或参与方 ID 配置不完整：" + templateName);
        }
        if (remote == null) {
            throw new ServiceException("腾讯电子签中未找到或当前企业不可使用模板：" + templateName);
        }
        if (!Boolean.TRUE.equals(remote.getPublished()) || !Long.valueOf(1L).equals(remote.getAvailable())) {
            throw new ServiceException("腾讯电子签模板尚未发布或不可用：" + templateName);
        }
        if (firstText(remote.getTemplateVersion()) != null
            && !remote.getTemplateVersion().trim().equals(local.getTemplateVersion().trim())) {
            throw new ServiceException("腾讯电子签模板版本与后台配置不一致：" + templateName);
        }
        boolean organizationRecipientExists = remote.getRecipients() != null
            && java.util.Arrays.stream(remote.getRecipients()).anyMatch(item -> item != null
                && local.getOrganizationRecipientId().equals(item.getRecipientId()));
        boolean personRecipientExists = remote.getRecipients() != null
            && java.util.Arrays.stream(remote.getRecipients()).anyMatch(item -> item != null
                && counterpartyRecipientId.equals(item.getRecipientId()));
        if (!organizationRecipientExists || !personRecipientExists) {
            throw new ServiceException("腾讯电子签模板参与方 ID 与后台配置不一致：" + templateName);
        }
        boolean organizationComponentExists = remote.getSignComponents() != null
            && java.util.Arrays.stream(remote.getSignComponents()).anyMatch(item -> item != null
                && local.getOrganizationRecipientId().equals(item.getComponentRecipientId()));
        boolean personComponentExists = remote.getSignComponents() != null
            && java.util.Arrays.stream(remote.getSignComponents()).anyMatch(item -> item != null
                && counterpartyRecipientId.equals(item.getComponentRecipientId()));
        if (!organizationComponentExists || !personComponentExists) {
            throw new ServiceException("腾讯电子签模板未同时配置企业公章和个人签名控件：" + templateName);
        }
    }

    private void verifyFrozenTemplate(DistContractSignRecord record,
                                      EnterpriseContext enterprise) throws Exception {
        DistContractTemplate frozen = new DistContractTemplate();
        frozen.setTemplateKey(record.getContractType().getValue());
        frozen.setTemplateName(record.getContractTitle());
        frozen.setTemplateCode(record.getTemplateCode());
        frozen.setTemplateVersion(record.getTemplateVersion());
        frozen.setOrganizationRecipientId(record.getOrganizationRecipientId());
        frozen.setPersonRecipientId(record.getPersonRecipientId());
        if (record.getContractType() == com.ruoyi.backend.enums.ContractType.REGION_OPERATION) {
            frozen.setCounterpartyOrganizationRecipientId(record.getPersonRecipientId());
        }
        verifyTemplate(frozen, loadRemoteTemplates(enterprise).get(record.getTemplateCode()));
    }

    private EssClient client(EnterpriseContext enterprise) {
        return new EssClient(new Credential(enterprise.secretId(), enterprise.secretKey()),
            properties.getRegion());
    }

    private void requireConfigured(EnterpriseContext enterprise) {
        if (!properties.isEnabled()
            || firstText(enterprise.secretId()) == null
            || firstText(enterprise.secretKey()) == null
            || firstText(enterprise.operatorUserId()) == null
            || firstText(enterprise.organizationId()) == null
            || firstText(enterprise.organizationName()) == null) {
            throw new ServiceException("腾讯电子签未启用，或访问凭证、企业身份配置不完整");
        }
    }

    private EnterpriseContext resolveEnterprise(DistContractSignRecord record) {
        DistCompany company = record.getCompanyId() == null ? null : companyMapper.selectById(record.getCompanyId());
        if (company == null) {
            throw new ServiceException("合同未绑定有效的分公司主体");
        }
        String organizationName = firstText(company.getTencentOrganizationName(), company.getCompanyName());
        if (firstText(record.getPartyAName()) == null
            || !record.getPartyAName().trim().equals(organizationName)) {
            throw new ServiceException("合同甲方与腾讯电子签企业主体名称不一致，请核对分公司电子签配置");
        }
        return enterpriseContext(company, record.getCompanyTenantId(), record.getSealId());
    }

    private EnterpriseContext resolveEnterprise(DistCompany company) {
        if (company == null || company.getId() == null) {
            throw new ServiceException("分公司主体不存在");
        }
        return enterpriseContext(company, company.getTencentOrganizationId(), company.getTencentSealId());
    }

    private EnterpriseContext enterpriseContext(DistCompany company, String organizationId, String sealId) {
        return new EnterpriseContext(
            String.valueOf(company.getId()),
            properties.getSecretId(),
            properties.getSecretKey(),
            company.getTencentOperatorUserId(),
            organizationId,
            firstText(company.getTencentOrganizationName(), company.getCompanyName()),
            company.getTencentSignerName(),
            company.getTencentSignerMobile(),
            sealId
        );
    }

    private Map<String, Object> operator(EnterpriseContext enterprise) {
        Map<String, Object> operator = new LinkedHashMap<>();
        operator.put("UserId", enterprise.operatorUserId());
        operator.put("OrganizationId", enterprise.organizationId());
        return operator;
    }

    private record EnterpriseContext(String code, String secretId, String secretKey,
                                     String operatorUserId, String organizationId,
                                     String organizationName, String organizationSignerName,
                                     String organizationSignerMobile, String defaultSealId) {
    }

    private void verifySignature(String rawBody, String contentSignature) {
        String token = firstText(properties.getCallbackVerifyToken());
        if (token == null) {
            throw new ServiceException("腾讯电子签回调验签令牌未配置");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(token.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = "sha256=" + hex(mac.doFinal(rawBody.getBytes(StandardCharsets.UTF_8)));
            if (contentSignature == null || !MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                contentSignature.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8))) {
                throw new ServiceException("腾讯电子签回调签名校验失败");
            }
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ServiceException("无法校验腾讯电子签回调签名");
        }
    }

    private String decrypt(String encrypted) throws Exception {
        String key = firstText(properties.getCallbackEncryptionKey());
        if (key == null || key.getBytes(StandardCharsets.UTF_8).length != 32) {
            throw new ServiceException("腾讯电子签回调加密密钥必须为32字节");
        }
        byte[] keyBytes = key.getBytes(StandardCharsets.UTF_8);
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keyBytes, "AES"),
            new IvParameterSpec(java.util.Arrays.copyOf(keyBytes, 16)));
        return new String(cipher.doFinal(Base64.getDecoder().decode(encrypted)), StandardCharsets.UTF_8);
    }

    private int normalizeExpireSeconds() {
        int value = properties.getSignUrlExpireSeconds() == null ? 1800 : properties.getSignUrlExpireSeconds();
        return Math.max(1800, Math.min(value, 7_776_000));
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : value.asText();
    }

    private Long number(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isNumber() ? value.asLong() : null;
    }

    /**
     * 回调签名只能证明报文由持有令牌的一方生成，不能阻止旧报文被再次投递。
     * 这里限制供应商业务时间，配合控制器的报文摘要幂等键共同缩小重放窗口。
     */
    private void validateCallbackTime(long occurredAt) {
        long now = Instant.now().getEpochSecond();
        long maxAge = normalizeSeconds(properties.getCallbackMaxAgeSeconds(), 604800, 60, 2592000);
        long futureSkew = normalizeSeconds(properties.getCallbackFutureSkewSeconds(), 300, 0, 3600);
        if (occurredAt < now - maxAge || occurredAt > now + futureSkew) {
            throw new ServiceException("腾讯电子签回调业务时间超出允许窗口");
        }
    }

    private long normalizeSeconds(Integer value, int defaultValue, int min, int max) {
        int normalized = value == null ? defaultValue : value;
        return Math.max(min, Math.min(normalized, max));
    }

    private String firstText(String... values) {
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                return value.trim();
            }
        }
        return null;
    }

    private String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte item : bytes) result.append(String.format("%02x", item));
        return result.toString();
    }
}
