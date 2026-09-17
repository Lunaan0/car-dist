package com.ruoyi.backend.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.config.TencentEssProperties;
import com.ruoyi.backend.entity.domain.DistContractParticipant;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.entity.domain.DistContractTemplate;
import com.ruoyi.backend.entity.domain.DistContractFlowConfig;
import com.ruoyi.backend.entity.domain.DistContractFlowParticipant;
import com.ruoyi.backend.entity.dto.ElectronicContractCallbackDTO;
import com.ruoyi.backend.entity.dto.ElectronicContractParticipantCallbackDTO;
import com.ruoyi.backend.enums.ContractBizType;
import com.ruoyi.backend.mapper.DistCompanyMapper;
import com.ruoyi.backend.service.ElectronicSignProvider;
import com.ruoyi.backend.service.ElectronicSignFlowCreationException;
import com.ruoyi.common.exception.ServiceException;
import com.tencentcloudapi.common.AbstractModel;
import com.tencentcloudapi.common.Credential;
import com.tencentcloudapi.common.exception.TencentCloudSDKException;
import com.tencentcloudapi.common.profile.ClientProfile;
import com.tencentcloudapi.common.profile.HttpProfile;
import com.tencentcloudapi.ess.v20201111.EssClient;
import com.tencentcloudapi.ess.v20201111.models.CreateDocumentRequest;
import com.tencentcloudapi.ess.v20201111.models.CreateDocumentResponse;
import com.tencentcloudapi.ess.v20201111.models.CancelFlowRequest;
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
import com.tencentcloudapi.ess.v20201111.models.DescribeOrganizationVerifyStatusRequest;
import com.tencentcloudapi.ess.v20201111.models.DescribeOrganizationVerifyStatusResponse;
import com.tencentcloudapi.ess.v20201111.models.StartFlowRequest;
import com.tencentcloudapi.ess.v20201111.models.StartFlowResponse;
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
import java.util.Comparator;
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

    /** 旧版一次性校验入口，仅供历史兼容；新后台使用主体校验和单模板校验两个入口。 */
    public void verifyCompanyConfiguration(DistCompany company, List<DistContractTemplate> templates) {
        verifyCompanyIdentity(company);
        EnterpriseContext enterprise = resolveEnterprise(company);
        try {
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

    /**
     * 主体级联机校验只确认企业身份、经办人和印章，不读取任何合同模板。
     * 合同模板由 verifyCompanyTemplate 按实际合同类型单独校验。
     */
    public void verifyCompanyIdentity(DistCompany company) {
        EnterpriseContext enterprise = resolveEnterprise(company);
        requireConfigured(enterprise);
        if (firstText(enterprise.defaultSealId()) == null) {
            throw new ServiceException("腾讯电子签企业印章 ID 配置不完整");
        }
        try {
            verifyEnterpriseIdentity(enterprise);
            verifyEnterpriseSeal(enterprise);
        } catch (ServiceException exception) {
            throw exception;
        } catch (TencentCloudSDKException exception) {
            throw new ServiceException("腾讯电子签主体联机校验失败：" + exception.getMessage());
        } catch (Exception exception) {
            throw new ServiceException("构造腾讯电子签主体校验请求失败：" + exception.getMessage());
        }
    }

    /** 按单个合同模板校验腾讯模板发布状态、版本、RecipientId 和签署控件。 */
    public void verifyCompanyTemplate(DistCompany company, DistContractTemplate template) {
        if (template == null) {
            throw new ServiceException("腾讯电子签合同模板不存在");
        }
        EnterpriseContext enterprise = resolveEnterprise(company);
        requireConfigured(enterprise);
        try {
            // 按目标 TemplateId 查询，避免一次校验拉取并检查其他合同类型模板。
            verifyTemplate(template, loadRemoteTemplate(enterprise, template.getTemplateCode()));
        } catch (ServiceException exception) {
            throw exception;
        } catch (TencentCloudSDKException exception) {
            throw new ServiceException("腾讯电子签合同模板联机校验失败：" + exception.getMessage());
        } catch (Exception exception) {
            throw new ServiceException("构造腾讯电子签合同模板校验请求失败：" + exception.getMessage());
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
            // 模板是腾讯后台配置的唯一流程来源。除了校验模板外，同时拿到其参与方顺序，
            // 避免本系统的默认参与人顺序或 Unordered 值覆盖腾讯模板规则。
            TemplateInfo remoteTemplate = verifyFrozenTemplate(record, enterprise);
            Map<String, Object> createBody = new LinkedHashMap<>();
            createBody.put("Operator", operator(enterprise));
            JsonNode flowConfig = flowConfig(record);
            createBody.put("FlowName", record.getContractTitle());
            String configuredFlowType = text(flowConfig, "flowType");
            String templateFlowType = remoteTemplate != null && remoteTemplate.getUserFlowType() != null
                ? firstText(remoteTemplate.getUserFlowType().getName()) : null;
            // 新合同不再复制本地流程配置；有腾讯模板自定义合同类型时沿用该值，
            // 未配置时省略可选 FlowType，避免用本系统 contractType 覆盖腾讯模板规则。
            if (configuredFlowType != null) {
                createBody.put("FlowType", configuredFlowType);
            } else if (templateFlowType != null) {
                createBody.put("FlowType", templateFlowType);
            }
            long deadlineSeconds = flowConfig.path("deadlineSeconds").asLong(30L * 24 * 3600);
            createBody.put("DeadLine", Instant.now().plusSeconds(deadlineSeconds).getEpochSecond());
            boolean unordered = flowConfig.has("unordered")
                ? flag(flowConfig, "unordered", false)
                : isTemplateUnordered(remoteTemplate);
            createBody.put("Unordered", unordered);
            if (flowConfig.hasNonNull("remindedOnSeconds")) {
                createBody.put("RemindedOn", Instant.now().plusSeconds(flowConfig.path("remindedOnSeconds").asLong()).getEpochSecond());
            }
            if (flowConfig.hasNonNull("customShowMap")) {
                createBody.put("CustomShowMap", flowConfig.path("customShowMap").asText());
            }
            createBody.put("UserData", Base64.getEncoder().encodeToString(
                ("contractRecordId=" + record.getId()).getBytes(StandardCharsets.UTF_8)));
            createBody.put("Approvers", buildApprovers(record, participants, enterprise, remoteTemplate));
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
            record.setProviderDocumentId(ignored.getDocumentId());
            record.setProviderRequestId(firstText(ignored.getRequestId(), created.getRequestId()));

            record.setProviderFlowId(createdFlowId);
            if (!formFields.isEmpty()) {
                // 有发起方控件时腾讯会异步合成 PDF，必须等 DocumentFill SUCCESS 回调。
                record.setProviderStatus("document_creating");
                return createdFlowId;
            }
            startFlow(record);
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
    public void startFlow(DistContractSignRecord record) {
        EnterpriseContext enterprise = resolveEnterprise(record);
        requireConfigured(enterprise);
        if (firstText(record.getProviderFlowId()) == null) {
            throw new ServiceException("腾讯电子签流程编号不能为空");
        }
        try {
            StartFlowRequest request = AbstractModel.fromJsonString(
                objectMapper.writeValueAsString(Map.of("Operator", operator(enterprise),
                    "FlowId", record.getProviderFlowId())), StartFlowRequest.class);
            StartFlowResponse response = client(enterprise).StartFlow(request);
            record.setProviderRequestId(response.getRequestId());
            record.setProviderStatus("signing");
        } catch (TencentCloudSDKException exception) {
            throw new ServiceException("腾讯电子签启动合同流程失败：" + exception.getMessage());
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ServiceException("构造腾讯电子签启动流程请求失败：" + exception.getMessage());
        }
    }

    /**
     * 查询指定企业可用模板的参与方标识。
     *
     * <p>RecipientId 是腾讯模板内部角色标识，不是本系统用户 ID。该查询仅供后台维护
     * 公司×模板映射时核对并保存参与方标识，云端凭证、操作人手机号等敏感字段不会返回。</p>
     *
     * @param companyId 配置该腾讯电子签主体的分公司 ID
     * @param templateId 腾讯电子签模板 ID
     * @return 模板基础信息和发起方、签署方角色列表
     */
    public Map<String, Object> describeTemplateRecipients(Long companyId, String templateId) {
        if (companyId == null) {
            throw new ServiceException("分公司主体不能为空");
        }
        if (firstText(templateId) == null) {
            throw new ServiceException("腾讯电子签模板 ID 不能为空");
        }
        DistCompany company = companyMapper.selectById(companyId);
        EnterpriseContext enterprise = resolveEnterprise(company);
        requireConfigured(enterprise);
        try {
            DescribeFlowTemplatesRequest request = AbstractModel.fromJsonString(
                objectMapper.writeValueAsString(Map.of(
                    "Operator", operator(enterprise),
                    "ContentType", 0L,
                    "Filters", List.of(Map.of("Key", "template-id", "Values", List.of(templateId.trim())))
                )), DescribeFlowTemplatesRequest.class);
            DescribeFlowTemplatesResponse response = client(enterprise).DescribeFlowTemplates(request);
            TemplateInfo[] templates = response.getTemplates();
            if (templates == null || templates.length == 0 || templates[0] == null) {
                throw new ServiceException("腾讯电子签中未找到该模板，或当前企业无权访问：" + templateId);
            }
            TemplateInfo template = templates[0];
            List<Map<String, Object>> participants = new ArrayList<>();
            if (template.getPromoter() != null) {
                var promoter = template.getPromoter();
                participants.add(templateParticipant("PROMOTER", promoter.getRecipientId(), promoter.getRoleName(),
                    promoter.getRecipientType(), promoter.getRoutingOrder()));
            }
            if (template.getRecipients() != null) {
                for (var recipient : template.getRecipients()) {
                    if (recipient != null) {
                        participants.add(templateParticipant("RECIPIENT", recipient.getRecipientId(), recipient.getRoleName(),
                            recipient.getRecipientType(), recipient.getRoutingOrder()));
                    }
                }
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("templateId", template.getTemplateId());
            result.put("templateName", template.getTemplateName());
            result.put("templateVersion", template.getTemplateVersion());
            result.put("participants", participants);
            return result;
        } catch (ServiceException exception) {
            throw exception;
        } catch (TencentCloudSDKException exception) {
            throw new ServiceException("查询腾讯电子签模板参与方失败：" + exception.getMessage());
        } catch (Exception exception) {
            throw new ServiceException("构造腾讯电子签模板参与方查询请求失败：" + exception.getMessage());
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
        if (rawBody == null || rawBody.isBlank()) {
            throw new ServiceException("腾讯电子签回调请求体不能为空");
        }
        verifySignature(rawBody, contentSignature);
        try {
            JsonNode envelope = objectMapper.readTree(rawBody);
            JsonNode encrypted = envelope.hasNonNull("encrypt") ? envelope.get("encrypt") : envelope.get("Encrypt");
            String clearBody = encrypted != null && !encrypted.isNull()
                ? decrypt(encrypted.asText()) : rawBody;
            JsonNode root = objectMapper.readTree(clearBody);
            JsonNode data = root.path("MsgData");
            ElectronicContractCallbackDTO callback = new ElectronicContractCallbackDTO();
            callback.setMessageId(firstText(text(root, "MsgId"), text(root, "MessageId")));
            callback.setDocumentId(firstText(text(data, "DocumentId"), text(data, "FileId")));
            callback.setEventType(text(root, "MsgType"));
            callback.setFlowId(firstText(text(data, "FlowId"), text(root, "FlowId")));
            callback.setFlowStatus(firstText(text(data, "FlowCallbackStatus"), text(data, "FlowStatus"),
                text(data, "DocumentFileStatus"), text(root, "FlowStatus")));
            callback.setFlowCallbackStatus(integer(data, "FlowCallbackStatus"));
            callback.setFlowCallbackShowStatus(firstText(text(data, "FlowCallbackShowStatus"),
                text(data, "FlowShowStatus")));
            callback.setSignedFileUrl(firstText(text(data, "SignedFileUrl"), text(data, "FileUrl")));
            callback.setEvidenceUrl(firstText(text(data, "EvidenceUrl"), text(data, "EvidenceReportUrl")));
            Long occurredAt = number(data, "OccurTime");
            if (occurredAt == null) {
                occurredAt = number(data, "OperateTime");
            }
            if (occurredAt == null) {
                occurredAt = number(root, "CreateTime");
            }
            if (occurredAt == null) {
                /*
                 * 腾讯电子签不同回调事件的时间字段并不完全一致，部分通知只携带 MsgId、
                 * MsgType 与 MsgData。此时不能因缺少可选业务时间而返回 500，否则腾讯会
                 * 无意义地重复投递同一份已验签报文。
                 *
                 * 回调仍先经过 Content-Signature 验签，随后由 MsgId/请求摘要完成重放防护；
                 * 因此这里只将“收到该可信通知的时间”作为排序和审计兜底，而不是伪造腾讯
                 * 侧的业务发生时间。
                 */
                occurredAt = Instant.now().getEpochSecond();
            }
            validateCallbackTime(occurredAt);
            callback.setOccurredAt(occurredAt);
            JsonNode approvers = data.path("Approvers");
            if (approvers.isArray()) {
                for (JsonNode approver : approvers) {
                    ElectronicContractParticipantCallbackDTO participant = new ElectronicContractParticipantCallbackDTO();
                    participant.setParticipantId(firstText(text(approver, "RecipientId"), text(approver, "ApproverId")));
                    participant.setParticipantRole(text(approver, "CustomApproverTag"));
                    participant.setCallbackStatus(integer(approver, "ApproveCallbackStatus"));
                    participant.setCallbackShowStatus(firstText(text(approver, "ApproveCallbackShowStatus"),
                        text(approver, "ApproveStatus")));
                    participant.setOccurredAt(firstNonNull(number(approver, "ApproveTime"), occurredAt));
                    participant.setApproverType(integer(approver, "ApproverType"));
                    callback.getParticipants().add(participant);
                }
            }
            if (callback.getParticipants().isEmpty()) {
                ElectronicContractParticipantCallbackDTO participant = new ElectronicContractParticipantCallbackDTO();
                participant.setParticipantId(firstText(text(data, "RecipientId"), text(data, "ApproverId")));
                participant.setParticipantRole(text(data, "CustomApproverTag"));
                participant.setCallbackStatus(integer(data, "ApproveCallbackStatus"));
                participant.setCallbackShowStatus(firstText(text(data, "ApproveCallbackShowStatus"),
                    text(data, "ApproverStatus"), text(data, "Status")));
                participant.setOccurredAt(occurredAt);
                if (participant.getParticipantId() != null || participant.getParticipantRole() != null) {
                    callback.getParticipants().add(participant);
                }
            }
            if (!callback.getParticipants().isEmpty()) {
                ElectronicContractParticipantCallbackDTO participant = callback.getParticipants().get(0);
                callback.setParticipantId(participant.getParticipantId());
                callback.setParticipantRole(participant.getParticipantRole());
                callback.setParticipantStatus(firstText(string(participant.getCallbackStatus()),
                    participant.getCallbackShowStatus()));
            }
            callback.setRawBody(rawBody);
            callback.setRawBodySha256(sha256(rawBody));
            callback.setContentSignature(contentSignature);
            if (firstText(callback.getFlowId()) == null
                && ("FlowStatusChange".equals(callback.getEventType())
                    || "FLOW_COMPLETED".equals(callback.getEventType()))) {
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
                                                      EnterpriseContext enterprise,
                                                      TemplateInfo remoteTemplate) {
        List<Map<String, Object>> result = new ArrayList<>();
        orderParticipantsByTemplate(participants, remoteTemplate).forEach(participant ->
            result.add(buildApprover(record, participant, enterprise)));
        return result;
    }

    /**
     * CreateFlow 要求 Approvers 顺序与模板中参与方定义顺序一致。新合同不再保存本地流程顺序，
     * 因此优先按 DescribeFlowTemplates 返回的 Recipient 顺序排序；历史合同没有远端顺序时，
     * 才回退到其冻结的本地 signOrder。
     */
    private List<DistContractParticipant> orderParticipantsByTemplate(
        List<DistContractParticipant> participants, TemplateInfo remoteTemplate) {
        Comparator<DistContractParticipant> fallback = Comparator.comparing(
            DistContractParticipant::getSignOrder, java.util.Comparator.nullsLast(Integer::compareTo))
            .thenComparing(DistContractParticipant::getId,
                java.util.Comparator.nullsLast(Long::compareTo));
        if (remoteTemplate == null) {
            return participants.stream().sorted(fallback).toList();
        }
        Map<String, TemplateParticipantOrder> remoteOrder = templateParticipantOrder(remoteTemplate);
        if (remoteOrder.isEmpty()) {
            return participants.stream().sorted(fallback).toList();
        }
        return participants.stream().sorted(
            Comparator.comparingInt((DistContractParticipant item) ->
                    participantOrder(remoteOrder, item))
                .thenComparingInt(item -> participantOrderIndex(remoteOrder, item))
                .thenComparing(fallback)
        ).toList();
    }

    private Map<String, TemplateParticipantOrder> templateParticipantOrder(TemplateInfo remoteTemplate) {
        Map<String, TemplateParticipantOrder> result = new HashMap<>();
        int sequence = 0;
        if (remoteTemplate.getPromoter() != null
            && firstText(remoteTemplate.getPromoter().getRecipientId()) != null) {
            String recipientId = firstText(remoteTemplate.getPromoter().getRecipientId());
            result.put(recipientId, new TemplateParticipantOrder(
                remoteTemplate.getPromoter().getRoutingOrder() == null
                    ? sequence : Math.toIntExact(remoteTemplate.getPromoter().getRoutingOrder()), sequence));
            sequence++;
        }
        if (remoteTemplate.getRecipients() != null) {
            for (var recipient : remoteTemplate.getRecipients()) {
                if (recipient == null || firstText(recipient.getRecipientId()) == null) continue;
                String recipientId = firstText(recipient.getRecipientId());
                int routingOrder = recipient.getRoutingOrder() == null
                    ? sequence : Math.toIntExact(recipient.getRoutingOrder());
                result.putIfAbsent(recipientId, new TemplateParticipantOrder(routingOrder, sequence));
                sequence++;
            }
        }
        return result;
    }

    private int participantOrder(Map<String, TemplateParticipantOrder> remoteOrder,
                                 DistContractParticipant participant) {
        TemplateParticipantOrder order = remoteOrder.get(firstText(participant.getProviderParticipantId()));
        return order == null ? Integer.MAX_VALUE : order.routingOrder();
    }

    private int participantOrderIndex(Map<String, TemplateParticipantOrder> remoteOrder,
                                      DistContractParticipant participant) {
        TemplateParticipantOrder order = remoteOrder.get(firstText(participant.getProviderParticipantId()));
        return order == null ? Integer.MAX_VALUE : order.sequence();
    }

    /** 腾讯模板 SignOrder 为 [-1] 表示无序，其余值表示按模板配置的顺序签署。 */
    private boolean isTemplateUnordered(TemplateInfo remoteTemplate) {
        if (remoteTemplate == null || remoteTemplate.getSignOrder() == null
            || remoteTemplate.getSignOrder().length == 0) {
            return false;
        }
        for (Long order : remoteTemplate.getSignOrder()) {
            if (order == null || order.longValue() != -1L) return false;
        }
        return true;
    }

    private record TemplateParticipantOrder(int routingOrder, int sequence) {
    }

    private List<Map<String, Object>> buildTemplateFields(DistContractSignRecord record) {
        if (firstText(record.getContentSnapshot()) == null) {
            return List.of();
        }
        try {
            JsonNode root = objectMapper.readTree(record.getContentSnapshot());
            List<Map<String, Object>> fields = new ArrayList<>();
            JsonNode mappings = templateFieldMappings(record);
            if (mappings.isArray() && mappings.size() > 0) {
                for (JsonNode mapping : mappings) {
                    if (!flag(mapping, "enabled", true)) continue;
                    String sourceKey = text(mapping, "sourceKey");
                    String componentName = text(mapping, "componentName");
                    if (sourceKey == null || componentName == null) continue;
                    JsonNode value = root.get(sourceKey);
                    String rendered = renderField(value, mapping.path("transformType").asText("TEXT"), mapping.path("defaultValue").asText(null));
                    if (rendered != null) {
                        fields.add(Map.of("ComponentName", componentName, "ComponentValue", rendered));
                    } else if (flag(mapping, "required", false)) {
                        throw new ServiceException("合同业务字段缺少必填值：" + sourceKey + " -> " + componentName);
                    }
                }
            }
            return fields;
        } catch (ServiceException exception) {
            throw exception;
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
            int configuredApproverType = configuredApproverType(record, participant);
            if (configuredApproverType != 0 && configuredApproverType != 3) {
                throw new ServiceException("企业参与方的腾讯签署类型只能是 0 或 3");
            }
            if (firstText(signingEnterprise.defaultSealId()) == null) {
                throw new ServiceException("合同主体未配置腾讯电子签企业印章，主体编号："
                    + signingEnterprise.code());
            }
            // 腾讯 ApproverType=3 是企业授权签/静默签署，不要求也不应传入虚构的个人姓名或手机号。
            // 只有普通企业签署（0）才必须提供真实的企业经办签署人资料。
            approver.put("ApproverType", configuredApproverType);
            String participantOrganizationName = firstText(participant.getParticipantName());
            if (participantOrganizationName != null
                && participantOrganizationName.equals(signingEnterprise.organizationId())) {
                // 兼容旧数据把 OrganizationId 误写入企业名称的情况，避免腾讯按 ID 查找企业名称。
                participantOrganizationName = null;
            }
            approver.put("OrganizationName", firstText(participantOrganizationName,
                signingEnterprise.organizationName()));
            if (configuredApproverType == 0) {
                if (firstText(signingEnterprise.organizationSignerName()) == null
                    || firstText(signingEnterprise.organizationSignerMobile()) == null) {
                    throw new ServiceException("普通企业签署需要配置企业签署人姓名和手机号，主体编号："
                        + signingEnterprise.code());
                }
                approver.put("ApproverName", signingEnterprise.organizationSignerName());
                approver.put("ApproverMobile", signingEnterprise.organizationSignerMobile());
            }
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
        approver.put("NotifyType", configuredNotifyType(record, participant));
        approver.put("CustomApproverTag", configuredApproverTag(record, participant));
        return approver;
    }

    @Override
    public void cancelFlow(DistContractSignRecord record) {
        EnterpriseContext enterprise = resolveEnterprise(record);
        requireConfigured(enterprise);
        if (firstText(record.getProviderFlowId()) == null) {
            return;
        }
        try {
            CancelFlowRequest request = AbstractModel.fromJsonString(
                objectMapper.writeValueAsString(Map.of(
                    "Operator", operator(enterprise),
                    "FlowId", record.getProviderFlowId()
                )), CancelFlowRequest.class);
            var response = client(enterprise).CancelFlow(request);
            record.setProviderRequestId(response.getRequestId());
        } catch (TencentCloudSDKException exception) {
            throw new ServiceException("腾讯电子签撤销合同失败：" + exception.getMessage());
        } catch (Exception exception) {
            throw new ServiceException("构造腾讯电子签撤销请求失败：" + exception.getMessage());
        }
    }

    private int configuredApproverType(DistContractSignRecord record, DistContractParticipant participant) {
        if (record != null
            && record.getBizType() == ContractBizType.REGION_PROMOTION_APPLICATION
            && "organization".equals(participant.getParticipantType())) {
            // 联调阶段先使用普通企业签署，避免依赖他方企业自动签认证。
            return 0;
        }
        JsonNode configured = configuredParticipant(record, participant);
        if (configured != null && configured.has("approverType")) {
            return configured.path("approverType").asInt(
                "organization".equals(participant.getParticipantType()) ? 3 : 1);
        }
        return "organization".equals(participant.getParticipantType()) ? 3 : 1;
    }

    private String configuredNotifyType(DistContractSignRecord record, DistContractParticipant participant) {
        JsonNode configured = configuredParticipant(record, participant);
        return configured == null ? "NONE" : configured.path("notifyType").asText("NONE");
    }

    private String configuredApproverTag(DistContractSignRecord record, DistContractParticipant participant) {
        JsonNode configured = configuredParticipant(record, participant);
        if (configured == null) return participant.getParticipantRole();
        return firstText(configured.path("customApproverTag").asText(null), participant.getParticipantRole());
    }

    private JsonNode configuredParticipant(DistContractSignRecord record, DistContractParticipant participant) {
        JsonNode configured = flowConfig(record).path("participants");
        if (!configured.isArray()) return null;
        for (JsonNode item : configured) {
            if (participant.getParticipantRole() != null
                && participant.getParticipantRole().equals(text(item, "participantRole"))) {
                return item;
            }
            if (participant.getProviderParticipantId() != null
                && participant.getProviderParticipantId().equals(text(item, "recipientId"))) {
                return item;
            }
        }
        return null;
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

    /**
     * 腾讯平台的企业认证状态和操作员权限必须由云端确认；本地填写的企业 ID、操作员 ID
     * 只能作为映射，不能单独把主体标记为 ready。
     */
    private void verifyEnterpriseIdentity(EnterpriseContext enterprise) throws Exception {
        DescribeOrganizationVerifyStatusRequest request = AbstractModel.fromJsonString(
            objectMapper.writeValueAsString(Map.of("Operator", operator(enterprise))),
            DescribeOrganizationVerifyStatusRequest.class);
        DescribeOrganizationVerifyStatusResponse response = client(enterprise)
            .DescribeOrganizationVerifyStatus(request);
        if (response.getVerifyStatus() == null || response.getVerifyStatus().longValue() != 2L) {
            String status = response.getVerifyStatus() == null
                ? "unknown" : String.valueOf(response.getVerifyStatus());
            throw new ServiceException("腾讯电子签企业尚未完成认证，当前状态：" + status);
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

    private TemplateInfo loadRemoteTemplate(EnterpriseContext enterprise, String templateId) throws Exception {
        String normalized = firstText(templateId);
        if (normalized == null) return null;
        DescribeFlowTemplatesRequest request = AbstractModel.fromJsonString(
            objectMapper.writeValueAsString(Map.of(
                "Operator", operator(enterprise),
                "ContentType", 0L,
                "Filters", List.of(Map.of("Key", "template-id", "Values", List.of(normalized)))
            )), DescribeFlowTemplatesRequest.class);
        DescribeFlowTemplatesResponse response = client(enterprise).DescribeFlowTemplates(request);
        if (response.getTemplates() == null) return null;
        for (TemplateInfo item : response.getTemplates()) {
            if (item != null && normalized.equals(firstText(item.getTemplateId()))) return item;
        }
        return null;
    }

    private void verifyTemplate(DistContractTemplate local, TemplateInfo remote) {
        String templateName = firstText(local.getTemplateName(), local.getTemplateKey());
        boolean doubleEnterprise = firstText(local.getCounterpartyOrganizationRecipientId()) != null;
        String counterpartyRecipientId = doubleEnterprise
            ? local.getCounterpartyOrganizationRecipientId() : local.getPersonRecipientId();
        String personRecipientId = firstText(local.getPersonRecipientId());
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
        boolean organizationRecipientExists = remoteRecipientExists(remote, local.getOrganizationRecipientId());
        boolean personRecipientExists = remoteRecipientExists(remote, counterpartyRecipientId);
        if (!organizationRecipientExists || !personRecipientExists) {
            throw new ServiceException("腾讯电子签模板参与方 ID 与后台配置不一致：" + templateName);
        }
        boolean organizationComponentExists = remoteComponentExists(remote, local.getOrganizationRecipientId());
        boolean personComponentExists = remoteComponentExists(remote, counterpartyRecipientId);
        if (!organizationComponentExists || !personComponentExists) {
            throw new ServiceException("腾讯电子签模板未同时配置企业公章和个人签名控件：" + templateName);
        }
        // 双企业模板可额外配置个人 RecipientId（例如区域协议中的代理经办人）。
        // 若后台填写了该 ID，也必须一并确认它确实存在于腾讯模板并拥有签名控件。
        if (doubleEnterprise && personRecipientId != null
            && !personRecipientId.equals(counterpartyRecipientId)
            && (!remoteRecipientExists(remote, personRecipientId)
                || !remoteComponentExists(remote, personRecipientId))) {
            throw new ServiceException("腾讯电子签模板个人参与方 ID 与签署控件不一致：" + templateName);
        }
    }

    private TemplateInfo verifyFrozenTemplate(DistContractSignRecord record,
                                               EnterpriseContext enterprise) throws Exception {
        DistContractTemplate frozen = new DistContractTemplate();
        frozen.setTemplateKey(record.getContractType().getValue());
        frozen.setTemplateName(record.getContractTitle());
        frozen.setTemplateCode(record.getTemplateCode());
        frozen.setTemplateVersion(record.getTemplateVersion());
        frozen.setOrganizationRecipientId(record.getOrganizationRecipientId());
        frozen.setPersonRecipientId(record.getPersonRecipientId());
        if (record.getContractType() == com.ruoyi.backend.enums.ContractType.REGION_OPERATION) {
            frozen.setCounterpartyOrganizationRecipientId(firstText(
                record.getCounterpartyOrganizationRecipientId(), record.getPersonRecipientId()));
        }
        TemplateInfo remote = loadRemoteTemplate(enterprise, record.getTemplateCode());
        verifyTemplate(frozen, remote);
        // 新合同的参与方和控件规则完全以腾讯模板为准；只有旧合同冻结过本地流程
        // 快照时，才继续校验该历史快照引用的 RecipientId。
        if (record.getFlowConfigId() != null || firstText(record.getFlowConfigSnapshot()) != null) {
            JsonNode configured = flowConfig(record).path("participants");
            if (configured.isArray()) {
                List<String> recipientIds = new ArrayList<>();
                for (JsonNode item : configured) {
                    String recipientId = text(item, "recipientId");
                    if (recipientId != null) recipientIds.add(recipientId);
                }
                verifyAllConfiguredRecipients(remote, recipientIds, record.getContractTitle());
            }
        }
        return remote;
    }

    /** 新模板映射优先；历史合同继续从旧流程快照读取，保证已发起流程可重试。 */
    private JsonNode templateFieldMappings(DistContractSignRecord record) {
        if (record != null && firstText(record.getTemplateFieldMappingSnapshot()) != null) {
            try {
                JsonNode mappings = objectMapper.readTree(record.getTemplateFieldMappingSnapshot());
                return mappings.isArray() ? mappings : mappings.path("fieldMappings");
            } catch (Exception exception) {
                throw new ServiceException("电子签模板字段映射快照格式无效");
            }
        }
        return flowConfig(record).path("fieldMappings");
    }

    private EssClient client(EnterpriseContext enterprise) {
        HttpProfile httpProfile = new HttpProfile();
        httpProfile.setEndpoint(firstText(properties.getEndpoint(), "ess.test.ess.tencent.cn"));
        ClientProfile clientProfile = new ClientProfile();
        clientProfile.setHttpProfile(httpProfile);
        return new EssClient(new Credential(enterprise.secretId(), enterprise.secretKey()),
            properties.getRegion(), clientProfile);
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
        String companyName = firstText(company.getCompanyName());
        String partyAName = firstText(record.getPartyAName());
        // 新合同冻结腾讯控制台名称；历史合同可能冻结工商主体名称，二者均允许恢复流程。
        boolean legacyOrganizationIdAsName = partyAName != null
            && partyAName.equals(record.getCompanyTenantId());
        if (partyAName == null
            || (!partyAName.equals(organizationName) && !partyAName.equals(companyName)
                && !legacyOrganizationIdAsName)) {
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
        String configuredOrganizationName = firstText(company.getTencentOrganizationName());
        String organizationName = configuredOrganizationName != null
            && !configuredOrganizationName.equals(organizationId)
            ? configuredOrganizationName : firstText(company.getCompanyName());
        return new EnterpriseContext(
            String.valueOf(company.getId()),
            properties.getSecretId(),
            properties.getSecretKey(),
            company.getTencentOperatorUserId(),
            organizationId,
            organizationName,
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
                contentSignature.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8))) {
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
        if (value.isNumber()) return value.asLong();
        if (value.isTextual()) {
            try { return Long.parseLong(value.asText().trim()); } catch (NumberFormatException ignored) { }
        }
        return null;
    }

    private Map<String, Object> templateParticipant(String participantKind, String recipientId, String roleName,
                                                     String recipientType, Long routingOrder) {
        Map<String, Object> participant = new LinkedHashMap<>();
        participant.put("participantKind", participantKind);
        participant.put("recipientId", recipientId);
        participant.put("roleName", roleName);
        participant.put("recipientType", recipientType);
        participant.put("routingOrder", routingOrder);
        return participant;
    }

    /**
     * 校验一套流程配置引用的模板和企业身份。该方法只读腾讯元数据，不创建流程，
     * 因而不会消耗测试账号合同额度；全局配置在发布时由主体联机校验覆盖。
     */
    public void verifyFlowConfiguration(DistCompany company, DistContractFlowConfig config,
                                        List<DistContractFlowParticipant> participants) {
        if (company == null) throw new ServiceException("主体级流程配置缺少企业主体");
        EnterpriseContext enterprise = resolveEnterprise(company);
        requireConfigured(enterprise);
        if (firstText(config.getTemplateCode()) == null || firstText(config.getTemplateVersion()) == null) {
            throw new ServiceException("腾讯流程配置缺少模板 ID 或版本");
        }
        DistContractTemplate template = new DistContractTemplate();
        template.setTemplateKey(config.getContractType());
        template.setTemplateName(config.getConfigCode());
        template.setTemplateCode(config.getTemplateCode());
        template.setTemplateVersion(config.getTemplateVersion());
        participants.stream().filter(item -> "organization".equals(item.getParticipantType()))
            .findFirst().ifPresent(item -> template.setOrganizationRecipientId(item.getRecipientId()));
        participants.stream().filter(item -> "person".equals(item.getParticipantType()))
            .findFirst().ifPresent(item -> template.setPersonRecipientId(item.getRecipientId()));
        participants.stream().filter(item -> "party_b_company".equals(item.getParticipantRole()))
            .findFirst().ifPresent(item -> template.setCounterpartyOrganizationRecipientId(item.getRecipientId()));
        try {
            verifyEnterpriseSeal(enterprise);
            TemplateInfo remote = loadRemoteTemplates(enterprise).get(config.getTemplateCode());
            verifyTemplate(template, remote);
            verifyAllConfiguredRecipients(remote, participants.stream().map(DistContractFlowParticipant::getRecipientId)
                .filter(id -> id != null && !id.isBlank()).toList(), config.getConfigCode());
        } catch (ServiceException exception) {
            throw exception;
        } catch (TencentCloudSDKException exception) {
            throw new ServiceException("腾讯电子签流程配置联机校验失败：" + exception.getMessage());
        } catch (Exception exception) {
            throw new ServiceException("腾讯电子签流程配置联机校验失败：" + exception.getMessage());
        }
    }

    private boolean remoteRecipientExists(TemplateInfo remote, String recipientId) {
        if (remote == null || recipientId == null) return false;
        if (remote.getPromoter() != null && recipientId.equals(remote.getPromoter().getRecipientId())) return true;
        return remote.getRecipients() != null && java.util.Arrays.stream(remote.getRecipients())
            .anyMatch(item -> item != null && recipientId.equals(item.getRecipientId()));
    }

    private boolean remoteComponentExists(TemplateInfo remote, String recipientId) {
        return remote != null && recipientId != null && remote.getSignComponents() != null
            && java.util.Arrays.stream(remote.getSignComponents()).anyMatch(item -> item != null
                && recipientId.equals(item.getComponentRecipientId()));
    }

    private void verifyAllConfiguredRecipients(TemplateInfo remote, List<String> recipientIds, String name) {
        for (String recipientId : recipientIds) {
            if (!remoteRecipientExists(remote, recipientId)) {
                throw new ServiceException("腾讯电子签模板缺少流程参与方 RecipientId：" + name);
            }
            if (!remoteComponentExists(remote, recipientId)) {
                throw new ServiceException("腾讯电子签模板缺少参与方签署控件：" + name);
            }
        }
    }

    private JsonNode flowConfig(DistContractSignRecord record) {
        if (record == null || firstText(record.getFlowConfigSnapshot()) == null) return objectMapper.createObjectNode();
        try {
            return objectMapper.readTree(record.getFlowConfigSnapshot());
        } catch (Exception exception) {
            throw new ServiceException("电子签流程配置冻结快照格式无效");
        }
    }

    private String renderField(JsonNode value, String transform, String defaultValue) {
        if (value == null || value.isNull() || value.isContainerNode()) return firstText(defaultValue);
        if ("MONEY_CENTS".equals(transform) && value.isNumber()) {
            return java.math.BigDecimal.valueOf(value.asLong()).movePointLeft(2).toPlainString();
        }
        if ("BOOLEAN".equals(transform)) return Boolean.toString(value.asBoolean());
        return value.asText();
    }

    private boolean flag(JsonNode node, String field, boolean defaultValue) {
        JsonNode value = node == null ? null : node.get(field);
        if (value == null || value.isNull()) return defaultValue;
        if (value.isBoolean()) return value.asBoolean();
        String text = value.asText();
        if ("1".equals(text) || "true".equalsIgnoreCase(text) || "yes".equalsIgnoreCase(text)) return true;
        if ("0".equals(text) || "false".equalsIgnoreCase(text) || "no".equalsIgnoreCase(text)) return false;
        return defaultValue;
    }

    private Integer integer(JsonNode node, String field) {
        Long value = number(node, field);
        return value == null ? null : Math.toIntExact(value);
    }

    private Long firstNonNull(Long first, Long second) {
        return first == null ? second : first;
    }

    private String string(Integer value) {
        return value == null ? null : String.valueOf(value);
    }

    private String sha256(String rawBody) {
        try {
            return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(rawBody.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new ServiceException("无法生成腾讯电子签回调摘要");
        }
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
