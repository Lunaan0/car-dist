package com.ruoyi.backend.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.config.QizongProperties;
import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.entity.domain.DistContractFlowConfig;
import com.ruoyi.backend.entity.domain.DistContractFlowParticipant;
import com.ruoyi.backend.entity.domain.DistContractParticipant;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.ruoyi.backend.entity.domain.DistContractTemplate;
import com.ruoyi.backend.entity.dto.ElectronicContractCallbackDTO;
import com.ruoyi.backend.entity.dto.ElectronicContractParticipantCallbackDTO;
import com.ruoyi.backend.mapper.DistCompanyMapper;
import com.ruoyi.backend.service.ElectronicSignFlowCreationException;
import com.ruoyi.backend.service.ElectronicSignProvider;
import com.ruoyi.backend.service.ElectronicSignTemplateDescription;
import com.ruoyi.backend.service.QizongApiClient;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** 企宗模板发起适配器。供应商的字段和状态只在本类内转换为项目通用模型。 */
@Service
public class QizongElectronicSignProvider implements ElectronicSignProvider {
    private static final String CODE = "qizong";
    private static final String FLOW_STATUS_EVENT = "FlowStatusChange";
    /** 企宗 FlowInfo.deadline 未传时默认一年；这里显式传值，避免不同部署环境出现不一致。 */
    private static final long DEFAULT_DEADLINE_SECONDS = 365L * 24L * 60L * 60L;
    private static final List<String> CALLBACK_STATUSES = List.of(
        "INIT", "PART", "ALL", "REJECT", "CANCEL", "WILLEXPIRE", "DEADLINE", "RELIEVED", "EXCEPTION");

    private final QizongProperties properties;
    private final QizongApiClient apiClient;
    private final ObjectMapper objectMapper;
    private final DistCompanyMapper companyMapper;

    public QizongElectronicSignProvider(QizongProperties properties, QizongApiClient apiClient,
                                        ObjectMapper objectMapper, DistCompanyMapper companyMapper) {
        this.properties = properties;
        this.apiClient = apiClient;
        this.objectMapper = objectMapper;
        this.companyMapper = companyMapper;
    }

    @Override
    public String providerCode() {
        return CODE;
    }

    public void verifyCompanyConfiguration(DistCompany company, List<DistContractTemplate> templates) {
        verifyCompanyIdentity(company);
        for (DistContractTemplate template : templates == null ? List.<DistContractTemplate>of() : templates) {
            verifyCompanyTemplate(company, template);
        }
    }

    /**
     * 联机校验企宗主体、经办人实名状态和指定印章。
     *
     * <p>模板查询只能证明应用有权限读取模板，不能证明主体已经完成实名，也不能证明合同
     * 发起时要使用的印章仍处于启用状态。企宗文档为这两个事实提供了独立接口，因此主体
     * “ready” 状态必须在三项检查全部成功后才能写入。</p>
     */
    public void verifyCompanyIdentity(DistCompany company) {
        Enterprise enterprise = resolveEnterprise(company, null);
        requireConfigured(enterprise);
        if (blank(company.getQizongSealId())) {
            throw new ServiceException("企宗主体未配置电子印章 ID");
        }

        JsonNode identity = apiClient.data(apiClient.call("organizationIdentityInfo", Map.of(
            "agent", agent(enterprise),
            "organizationOpenId", enterprise.organizationOpenId())));
        if (!identity.isObject()) {
            throw new ServiceException("企宗主体实名校验未返回有效数据");
        }
        String remoteOrganizationId = text(identity, "organizationOpenId", null);
        if (!blank(remoteOrganizationId) && !Objects.equals(remoteOrganizationId,
            enterprise.organizationOpenId())) {
            throw new ServiceException("企宗主体实名校验返回的组织 OpenId 不匹配");
        }
        String remoteOrganizationName = text(identity, "organizationName", null);
        if (blank(remoteOrganizationName)) {
            throw new ServiceException("企宗主体实名校验未返回企业名称");
        }
        if (!Objects.equals(remoteOrganizationName, enterprise.organizationName())) {
            throw new ServiceException("企宗主体实名校验返回的企业名称不匹配");
        }
        if (!identity.path("essRealNameStatus").asBoolean(false)) {
            throw new ServiceException("企宗企业尚未完成实名认证");
        }

        JsonNode seals = apiClient.data(apiClient.call("ChannelDescribeOrganizationSeals", Map.of(
            "agent", agent(enterprise), "limit", 100, "offset", 0,
            "infoType", 1, "sealId", company.getQizongSealId().trim())));
        JsonNode sealItems = seals.path("seals");
        if (!sealItems.isArray() || sealItems.isEmpty()) {
            throw new ServiceException("企宗主体未找到配置的电子印章");
        }
        boolean enabledSeal = false;
        for (JsonNode item : sealItems) {
            if (Objects.equals(company.getQizongSealId().trim(), text(item, "sealId", null))
                && "SUCCESS".equalsIgnoreCase(text(item, "sealStatus", ""))) {
                enabledSeal = true;
                break;
            }
        }
        if (!enabledSeal) {
            throw new ServiceException("企宗主体配置的电子印章尚未启用");
        }
    }

    public void verifyCompanyTemplate(DistCompany company, DistContractTemplate template) {
        if (template == null || blank(template.getTemplateCode())) {
            throw new ServiceException("企宗电子签模板 ID 不能为空");
        }
        Enterprise enterprise = resolveEnterprise(company, null);
        requireConfigured(enterprise);
        JsonNode remote = queryTemplate(enterprise, template.getTemplateCode());
        verifyTemplate(remote, template);
    }

    /**
     * 查询企宗模板并转换为供应商无关的模板描述。
     *
     * <p>查询结果中的 {@code templateType.typeStatus} 是企宗文档规定的唯一启用状态字段，
     * 不能只因为模板 ID 存在就允许发起。启用状态的判断集中在 {@link #queryTemplate}，
     * 这样主体校验、流程校验和后台角色查询都会使用同一条规则。</p>
     */
    @Override
    public ElectronicSignTemplateDescription describeTemplates(DistCompany company, String templateId) {
        Enterprise enterprise = resolveEnterprise(company, null);
        requireConfigured(enterprise);
        JsonNode template = queryTemplate(enterprise, templateId);
        List<ElectronicSignTemplateDescription.Role> roles = new ArrayList<>();
        JsonNode recipients = template.path("recipients");
        if (recipients.isArray()) {
            for (JsonNode recipient : recipients) {
                roles.add(new ElectronicSignTemplateDescription.Role(
                    text(recipient, "recipientId", ""),
                    text(recipient, "recipientType", ""),
                    text(recipient, "roleName", ""),
                    recipient.path("routingOrder").isNumber()
                        ? recipient.path("routingOrder").asInt() : null,
                    isPromoterFlag(recipient.path("isPromoter"))));
            }
        }
        return new ElectronicSignTemplateDescription(
            text(template, "templateId", templateId),
            text(template, "templateName", ""),
            text(template, "templateVersion", ""),
            true,
            roles);
    }

    @Override
    public String createAndStartFlow(DistContractSignRecord record, List<DistContractParticipant> participants) {
        Enterprise enterprise = resolveEnterprise(null, record);
        requireConfigured(enterprise);
        if (blank(record.getTemplateCode())) throw new ServiceException("当前合同尚未配置企宗模板 ID");
        String customerData = randomCustomerData();
        try {
            /*
             * 每次真正发起前都重新查询企宗模板。后台保存的模板校验结果只是配置审计快照，
             * 不能代替供应商当前状态；模板可能已被停用、升级版本或删除。这样实际调用顺序
             * 固定为 DescribeTemplates -> CreateFlowsByTemplates，远端模板和本地冻结角色
             * 不一致时不会产生一个无法正确签署的流程。
             */
            DistContractTemplate frozenTemplate = new DistContractTemplate();
            frozenTemplate.setTemplateCode(record.getTemplateCode());
            frozenTemplate.setTemplateVersion(record.getTemplateVersion());
            frozenTemplate.setOrganizationRoleKey(record.getOrganizationRoleKey());
            frozenTemplate.setPersonRoleKey(record.getPersonRoleKey());
            frozenTemplate.setCounterpartyOrganizationRoleKey(record.getCounterpartyOrganizationRoleKey());
            verifyTemplate(queryTemplate(enterprise, record.getTemplateCode()), frozenTemplate);
            Map<String, Object> flowInfo = new LinkedHashMap<>();
            flowInfo.put("flowName", limit(record.getContractTitle(), 200));
            flowInfo.put("flowCode", limit(record.getContractNo(), 200));
            flowInfo.put("templateId", record.getTemplateCode());
            flowInfo.put("flowDescription", limit(record.getContractTitle(), 1000));
            applyFrozenFlowOptions(record, flowInfo);
            flowInfo.put("components", buildComponents(record));
            flowInfo.put("flowApproverInfo", buildApprovers(record, participants));
            flowInfo.put("customerData", customerData);
            flowInfo.put("autoCancel", true);

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("agent", agent(enterprise));
            payload.put("flowInfo", flowInfo);
            payload.put("needPreview", false);
            JsonNode response = apiClient.call("CreateFlowsByTemplates", payload);
            JsonNode data = apiClient.data(response);
            String flowId = firstTextFromArray(data.path("flowIds"));
            if (blank(flowId)) throw new ServiceException("企宗创建流程后未返回 flowId");
            record.setProviderFlowId(flowId);
            record.setProviderRequestId(text(data, "requestId", text(response, "requestId", null)));
            record.setProviderStatus("INIT");
            record.setProviderCallbackCustomerDataHash(sha256(customerData));
            return flowId;
        } catch (ServiceException exception) {
            throw new ElectronicSignFlowCreationException("企宗创建合同流程失败：" + exception.getMessage(),
                record.getProviderFlowId(), exception);
        } catch (Exception exception) {
            throw new ElectronicSignFlowCreationException("构造企宗合同流程请求失败：" + exception.getMessage(),
                record.getProviderFlowId(), exception);
        }
    }

    /** 模板发起接口已经创建可签署流程，不存在额外的异步启动阶段。 */
    @Override
    public void startFlow(DistContractSignRecord record) {
        if (blank(record.getProviderFlowId())) throw new ServiceException("企宗流程编号不能为空");
        record.setProviderStatus("INIT");
    }

    /** 后台校验入口：返回模板角色，供主体×模板映射页面使用。 */
    public Map<String, Object> describeTemplateRecipients(Long companyId, String templateId) {
        if (companyId == null) throw new ServiceException("分公司主体不能为空");
        DistCompany company = companyMapper.selectById(companyId);
        ElectronicSignTemplateDescription description = describeTemplates(company, templateId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("templateId", description.templateId());
        result.put("templateName", description.templateName());
        result.put("templateVersion", description.templateVersion());
        List<Map<String, Object>> recipients = new ArrayList<>();
        for (ElectronicSignTemplateDescription.Role recipient : description.roles()) {
                Map<String, Object> item = new LinkedHashMap<>();
                // 供应商字段只在适配层转换，系统内部统一称为角色键。
                item.put("roleKey", recipient.roleKey());
                item.put("recipientType", recipient.roleType());
                item.put("roleName", recipient.roleName());
                item.put("routingOrder", recipient.routingOrder());
                item.put("isPromoter", recipient.promoter() ? 0 : 1);
                recipients.add(item);
        }
        result.put("recipients", recipients);
        return result;
    }

    @Override
    public String createSignUrl(DistContractSignRecord record, DistContractParticipant participant) {
        Enterprise enterprise = resolveEnterprise(null, record);
        requireConfigured(enterprise);
        if (blank(record.getProviderFlowId())) throw new ServiceException("企宗流程编号不能为空");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("agent", agent(enterprise));
        payload.put("flowId", record.getProviderFlowId());
        payload.put("flowApproverInfo", List.of(buildApprover(record, participant)));
        JsonNode data = apiClient.data(apiClient.call("ChannelCreateFlowSignUrl", payload));
        JsonNode links = data.path("flowApproverUrlInfos");
        JsonNode selected = selectSignUrl(links, participant);
        String url = selected == null ? null : text(selected, "signUrl", null);
        if (blank(url)) throw new ServiceException("企宗未返回签署 H5 地址");
        validateH5Url(url);
        return url;
    }

    @Override
    public void cancelFlow(DistContractSignRecord record) {
        Enterprise enterprise = resolveEnterprise(null, record);
        requireConfigured(enterprise);
        if (blank(record.getProviderFlowId())) throw new ServiceException("企宗流程编号不能为空");
        JsonNode data = apiClient.data(apiClient.call("ChannelCancelFlow", Map.of(
            "agent", agent(enterprise), "flowId", record.getProviderFlowId(),
            "cancelMessage", "平台撤销待签署合同")));
        record.setProviderRequestId(text(data, "requestId", record.getProviderRequestId()));
        record.setProviderStatus("CANCEL");
    }

    @Override
    public ElectronicContractCallbackDTO verifyAndDecodeCallback(String rawBody, String ignoredSignature) {
        if (rawBody == null || rawBody.isBlank()) throw new ServiceException("企宗回调请求体不能为空");
        try {
            JsonNode root = objectMapper.readTree(rawBody);
            if (!FLOW_STATUS_EVENT.equals(text(root, "msgType", null))) {
                throw new ServiceException("企宗回调消息类型不支持");
            }
            JsonNode data = root.path("msgData");
            if (!data.isObject()) throw new ServiceException("企宗回调缺少 msgData");
            ElectronicContractCallbackDTO callback = new ElectronicContractCallbackDTO();
            callback.setMessageId(text(root, "msgId", null));
            callback.setEventType(text(root, "msgType", null));
            callback.setFlowId(text(data, "flowId", null));
            callback.setOrganizationOpenId(text(data, "organizationOpenId", null));
            callback.setCustomerData(text(data, "customerData", null));
            if (!blank(callback.getCustomerData())) {
                callback.setCustomerDataSha256(sha256(callback.getCustomerData()));
            }
            callback.setFlowStatus(text(data, "flowStatus", null));
            callback.setFlowMessage(text(data, "flowMessage", null));
            callback.setOccurredAt(number(data, "occurTime", number(data, "createOn", Instant.now().getEpochSecond())));
            callback.setRawBodySha256(sha256(rawBody));
            JsonNode approvers = data.path("flowApproverInfo");
            if (approvers.isArray()) {
                for (JsonNode approver : approvers) {
                    ElectronicContractParticipantCallbackDTO item = new ElectronicContractParticipantCallbackDTO();
                    item.setParticipantId(firstNonBlank(text(approver, "operatorOpenId", null),
                        text(approver, "phoneNumber", null)));
                    item.setParticipantRole(text(approver, "signOrder", null));
                    item.setParticipantName(text(approver, "approveName", null));
                    item.setParticipantMobile(text(approver, "phoneNumber", null));
                    item.setCallbackShowStatus(text(approver, "approveStatus", null));
                    item.setCallbackMessage(text(approver, "approveMessage", null));
                    item.setOccurredAt(number(approver, "approveTime", callback.getOccurredAt()));
                    item.setSignOrder(approver.path("signOrder").isNumber() ? approver.path("signOrder").asInt() : null);
                    callback.getParticipants().add(item);
                }
            }
            if (!callback.getParticipants().isEmpty()) {
                ElectronicContractParticipantCallbackDTO first = callback.getParticipants().get(0);
                callback.setParticipantId(first.getParticipantId());
                callback.setParticipantRole(first.getParticipantRole());
                callback.setParticipantStatus(first.getCallbackShowStatus());
            }
            if (blank(callback.getMessageId())) throw new ServiceException("企宗回调缺少 msgId");
            if (blank(callback.getFlowId())) throw new ServiceException("企宗回调缺少 flowId");
            if (blank(callback.getOrganizationOpenId())) throw new ServiceException("企宗回调缺少 organizationOpenId");
            if (blank(callback.getCustomerData())) throw new ServiceException("企宗回调缺少 customerData");
            if (!CALLBACK_STATUSES.contains(callback.getFlowStatus().toUpperCase(java.util.Locale.ROOT))) {
                throw new ServiceException("企宗回调状态不支持：" + callback.getFlowStatus());
            }
            return callback;
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ServiceException("解析企宗回调失败：" + exception.getMessage());
        }
    }

    @Override
    public String getCompletedContractUrl(DistContractSignRecord record) {
        Enterprise enterprise = resolveEnterprise(null, record);
        requireConfigured(enterprise);
        if (blank(record.getProviderFlowId())) return null;
        JsonNode data = apiClient.data(apiClient.call("DescribeResourceUrlsByFlows", Map.of(
            "agent", agent(enterprise), "flowIds", List.of(record.getProviderFlowId()))));
        JsonNode flows = data.path("flowResourceUrlInfos");
        if (!flows.isArray() || flows.isEmpty()) return null;
        JsonNode resources = flows.get(0).path("resourceUrlInfos");
        if (!resources.isArray() || resources.isEmpty()) return null;
        return firstResourceUrl(resources);
    }

    public void verifyFlowConfiguration(DistCompany company, DistContractFlowConfig config,
                                        List<DistContractFlowParticipant> participants) {
        if (config == null || blank(config.getTemplateCode())) throw new ServiceException("企宗流程配置缺少模板 ID");
        Enterprise enterprise = resolveEnterprise(company, null);
        requireConfigured(enterprise);
        JsonNode remote = queryTemplate(enterprise, config.getTemplateCode());
        if (blank(text(remote, "templateId", null))) throw new ServiceException("企宗模板不存在");
        if (!blank(config.getTemplateVersion()) && !blank(text(remote, "templateVersion", null))
            && !Objects.equals(config.getTemplateVersion(), text(remote, "templateVersion", null))) {
            throw new ServiceException("企宗模板版本与流程配置不一致");
        }
        if (participants != null) {
            for (DistContractFlowParticipant participant : participants) {
                if (Boolean.FALSE.equals(participant.getEnabled()) || blank(participant.getRoleKey())) continue;
                if (!remoteRecipientExists(remote, participant.getRoleKey())) {
                    throw new ServiceException("企宗模板缺少流程参与方：" + participant.getRoleKey());
                }
            }
        }
    }

    private JsonNode queryTemplate(Enterprise enterprise, String templateId) {
        if (blank(templateId)) throw new ServiceException("企宗模板 ID 不能为空");
        JsonNode data = apiClient.data(apiClient.call("DescribeTemplates", Map.of(
            "agent", agent(enterprise), "templateId", templateId, "queryAllComponents", true,
            "limit", 1, "offset", 0)));
        JsonNode templates = data.path("templateInfo");
        if (!templates.isArray() || templates.isEmpty()) throw new ServiceException("企宗模板不存在：" + templateId);
        JsonNode template = templates.get(0);
        JsonNode templateType = template.path("templateType");
        JsonNode typeStatus = templateType.path("typeStatus");
        // 企宗返回的模板分类状态：1=启用，2=禁用。状态缺失也按不可用处理，
        // 防止联机响应不完整时误发起合同。
        if (!isIntegerOne(typeStatus)) {
            throw new ServiceException("企宗模板未启用或模板分类状态未知：" + templateId);
        }
        return template;
    }

    private boolean isIntegerOne(JsonNode value) {
        return value != null && ((value.isIntegralNumber() && value.asInt() == 1)
            || (value.isTextual() && "1".equals(value.asText().trim())));
    }

    private boolean isPromoterFlag(JsonNode value) {
        if (value == null || value.isNull()) return false;
        if (value.isIntegralNumber()) return value.asInt() == 0;
        if (value.isBoolean()) return value.asBoolean();
        return "0".equals(value.asText().trim()) || "true".equalsIgnoreCase(value.asText().trim());
    }

    private void verifyTemplate(JsonNode remote, DistContractTemplate local) {
        if (!Objects.equals(local.getTemplateCode(), text(remote, "templateId", null))) {
            throw new ServiceException("企宗模板 ID 与后台配置不一致");
        }
        String remoteVersion = text(remote, "templateVersion", null);
        if (!blank(local.getTemplateVersion()) && !blank(remoteVersion)
            && !Objects.equals(local.getTemplateVersion(), remoteVersion)) {
            throw new ServiceException("企宗模板版本与后台配置不一致");
        }
        for (String recipient : new String[] {local.getOrganizationRoleKey(), local.getPersonRoleKey(),
            local.getCounterpartyOrganizationRoleKey()}) {
            if (!blank(recipient) && !remoteRecipientExists(remote, recipient)) {
                throw new ServiceException("企宗模板缺少配置的参与方：" + recipient);
            }
        }
    }

    private boolean remoteRecipientExists(JsonNode template, String recipientId) {
        JsonNode recipients = template.path("recipients");
        if (!recipients.isArray()) return false;
        for (JsonNode item : recipients) if (Objects.equals(recipientId, text(item, "recipientId", null))) return true;
        return false;
    }

    private List<Map<String, Object>> buildApprovers(DistContractSignRecord record,
                                                       List<DistContractParticipant> participants) {
        if (participants == null || participants.isEmpty()) throw new ServiceException("合同签署参与方不能为空");
        return participants.stream().filter(Objects::nonNull)
            .sorted(Comparator.comparing(DistContractParticipant::getSignOrder,
                Comparator.nullsLast(Integer::compareTo)))
            .map(item -> buildApprover(record, item)).toList();
    }

    private void applyFrozenFlowOptions(DistContractSignRecord record, Map<String, Object> flowInfo) {
        if (blank(record.getFlowConfigSnapshot())) {
            // 新版合同以“主体×模板映射”为唯一配置来源，不一定有旧流程配置快照。
            // PDF 规定未传 deadline 时默认为一年；显式传入同一默认值，保证请求契约稳定。
            flowInfo.put("deadline", Instant.now().plusSeconds(DEFAULT_DEADLINE_SECONDS).getEpochSecond());
            return;
        }
        try {
            JsonNode snapshot = objectMapper.readTree(record.getFlowConfigSnapshot());
            long deadlineSeconds = snapshot.path("deadlineSeconds").asLong(0L);
            if (deadlineSeconds <= 0L) throw new ServiceException("企宗流程截止时间配置无效");
            flowInfo.put("deadline", Instant.now().plusSeconds(deadlineSeconds).getEpochSecond());
            if (snapshot.has("unordered") && !snapshot.get("unordered").isNull()) {
                flowInfo.put("unordered", snapshot.get("unordered").asBoolean());
            }
            String flowType = text(snapshot, "flowType", null);
            if (!blank(flowType)) flowInfo.put("flowType", limit(flowType, 48));
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ServiceException("企宗流程配置快照格式无效");
        }
    }

    private Map<String, Object> buildApprover(DistContractSignRecord record, DistContractParticipant participant) {
        if (blank(participant.getProviderParticipantId())) {
            throw new ServiceException("合同未冻结企宗模板参与方 ID");
        }
        Map<String, Object> approver = new LinkedHashMap<>();
        boolean organization = "organization".equalsIgnoreCase(participant.getParticipantType());
        approver.put("approverType", organization ? "ORGANIZATION" : "PERSON");
        approver.put("approveName", participant.getParticipantName());
        approver.put("phoneNumber", participant.getParticipantMobile());
        approver.put("recipientId", participant.getProviderParticipantId());
            approver.put("isPromoter", isPromoter(record, participant) ? "0" : "1");
        if (organization) {
            DistCompany company = participant.getOrganizationId() == null
                ? null : companyMapper.selectById(participant.getOrganizationId());
            if (company == null) throw new ServiceException("企宗企业参与方主体不存在");
            approver.put("organizationName", firstNonBlank(company.getQizongOrganizationName(), company.getCompanyName()));
            approver.put("organizationOpenId", company.getQizongOrganizationOpenId());
            approver.put("openId", company.getQizongOperatorOpenId());
            approver.put("phoneNumber", firstNonBlank(company.getQizongSignerMobile(), participant.getParticipantMobile()));
            approver.put("approveName", firstNonBlank(company.getQizongSignerName(), participant.getParticipantName()));
        } else if (blank(participant.getParticipantMobile())) {
            throw new ServiceException("个人签署参与方手机号不能为空");
        }
        return approver;
    }

    private JsonNode selectSignUrl(JsonNode links, DistContractParticipant participant) {
        if (links == null || !links.isArray() || links.isEmpty()) return null;
        String expectedRoleKey = participant == null ? null : participant.getProviderParticipantId();
        String expectedName = participant == null ? null : participant.getParticipantName();
        String expectedMobile = participant == null ? null : participant.getParticipantMobile();
        for (JsonNode link : links) {
            if (!blank(expectedRoleKey) && (Objects.equals(expectedRoleKey, text(link, "signId", null))
                || Objects.equals(expectedRoleKey, text(link, "recipientId", null)))) return link;
            if (!blank(expectedMobile) && Objects.equals(expectedMobile,
                    firstNonBlank(text(link, "mobile", null), text(link, "phoneNumber", null)))) return link;
            if (!blank(expectedName) && Objects.equals(expectedName,
                    firstNonBlank(text(link, "name", null), text(link, "approveName", null)))) return link;
        }
        return links.size() == 1 ? links.get(0) : null;
    }

    private List<Map<String, Object>> buildComponents(DistContractSignRecord record) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (blank(record.getContentSnapshot())) return result;
        try {
            JsonNode snapshot = objectMapper.readTree(record.getContentSnapshot());
            JsonNode mappings = blank(record.getTemplateFieldMappingSnapshot()) ? null
                : objectMapper.readTree(record.getTemplateFieldMappingSnapshot());
            if (mappings == null || !mappings.isArray()) return result;
            for (JsonNode mapping : mappings) {
                if (!mapping.path("enabled").asBoolean(true)) continue;
                String key = firstNonBlank(text(mapping, "componentId", null), text(mapping, "componentName", null));
                String sourceKey = text(mapping, "sourceKey", null);
                if (blank(key)) throw new ServiceException("企宗模板字段映射缺少控件 ID");
                boolean required = mapping.path("required").asBoolean(false);
                JsonNode value = !blank(sourceKey) ? snapshot.get(sourceKey) : null;
                if (value == null || value.isNull() || value.isContainerNode()
                    || (value.isTextual() && value.asText().isBlank())) {
                    String defaultValue = text(mapping, "defaultValue", null);
                    if (!blank(defaultValue)) {
                        value = objectMapper.getNodeFactory().textNode(defaultValue);
                    }
                }
                if (value == null || value.isNull() || value.isContainerNode()
                    || (value.isTextual() && value.asText().isBlank())) {
                    if (required) {
                        throw new ServiceException("企宗模板必填控件缺少业务值：" + key);
                    }
                    continue;
                }
                Map<String, Object> component = new LinkedHashMap<>();
                if (mapping.hasNonNull("componentId")) component.put("componentId", key);
                else component.put("componentName", key);
                component.put("componentValue", transformComponentValue(value, mapping, key));
                result.add(component);
            }
            return result;
        } catch (Exception exception) {
            throw new ServiceException("企宗模板发起控件快照格式无效");
        }
    }

    /**
     * 将后台配置的业务值转换为企宗 FormField.componentValue 所需的字符串。
     * valueType 约束来源值，transformType 决定发送给企宗的展示格式；两者都在发起前
     * 校验，避免把金额分值、布尔值或非法日期静默写入合同。
     */
    private String transformComponentValue(JsonNode value, JsonNode mapping, String componentKey) {
        String valueType = text(mapping, "valueType", "TEXT").toUpperCase(Locale.ROOT);
        String transformType = text(mapping, "transformType", "TEXT").toUpperCase(Locale.ROOT);
        String raw = value.asText();
        switch (valueType) {
            case "TEXT" -> { /* 任意标量均按文本发送。 */ }
            case "NUMBER" -> raw = numberText(value, raw, componentKey);
            case "BOOLEAN" -> raw = booleanText(value, raw, componentKey);
            case "DATE" -> raw = dateText(value, raw, componentKey);
            default -> throw new ServiceException("企宗模板字段值类型不支持：" + valueType);
        }
        return switch (transformType) {
            case "TEXT" -> raw;
            case "MONEY_CENTS" -> moneyText(value, raw, componentKey);
            case "BOOLEAN" -> booleanText(value, raw, componentKey);
            case "DATE" -> dateText(value, raw, componentKey);
            default -> throw new ServiceException("企宗模板字段转换方式不支持：" + transformType);
        };
    }

    private String numberText(JsonNode value, String raw, String componentKey) {
        try {
            return new BigDecimal(raw.trim()).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException exception) {
            throw new ServiceException("企宗模板数字控件值无效：" + componentKey);
        }
    }

    private String moneyText(JsonNode value, String raw, String componentKey) {
        try {
            BigDecimal cents = new BigDecimal(raw.trim());
            return cents.divide(BigDecimal.valueOf(100), 2, RoundingMode.UNNECESSARY)
                .stripTrailingZeros().toPlainString();
        } catch (ArithmeticException | NumberFormatException exception) {
            throw new ServiceException("企宗模板金额控件值无效（应为分）：" + componentKey);
        }
    }

    private String booleanText(JsonNode value, String raw, String componentKey) {
        if (value.isBoolean()) return Boolean.toString(value.asBoolean());
        if ("true".equalsIgnoreCase(raw) || "1".equals(raw)) return "true";
        if ("false".equalsIgnoreCase(raw) || "0".equals(raw)) return "false";
        throw new ServiceException("企宗模板布尔控件值无效：" + componentKey);
    }

    private String dateText(JsonNode value, String raw, String componentKey) {
        String normalized = raw.trim();
        try {
            if (value.isIntegralNumber()) {
                return Instant.ofEpochSecond(value.asLong())
                    .atZone(java.time.ZoneId.of(properties.getTimeZone())).toLocalDate()
                    .format(DateTimeFormatter.ofPattern("yyyy年MM月dd日"));
            }
            LocalDate date = LocalDate.parse(normalized, DateTimeFormatter.ISO_LOCAL_DATE);
            return date.format(DateTimeFormatter.ofPattern("yyyy年MM月dd日"));
        } catch (DateTimeParseException | ArithmeticException exception) {
            // 已经是企宗可接受的中文日期/业务日期文本时保留原值，避免破坏模板既有格式。
            if (!normalized.isBlank()) return normalized;
            throw new ServiceException("企宗模板日期控件值无效：" + componentKey);
        }
    }

    private Enterprise resolveEnterprise(DistCompany company, DistContractSignRecord record) {
        DistCompany resolved = company;
        if (resolved == null && record != null && record.getCompanyId() != null) resolved = companyMapper.selectById(record.getCompanyId());
        if (resolved == null) throw new ServiceException("合同未绑定有效的企宗电子签主体");
        return new Enterprise(resolved.getId(), firstNonBlank(
            record == null ? null : record.getCompanyTenantId(), resolved.getQizongOrganizationOpenId()),
            firstNonBlank(resolved.getQizongOrganizationName(), resolved.getCompanyName()),
            resolved.getQizongOperatorOpenId(), resolved.getQizongSignerName(), resolved.getQizongSignerMobile());
    }

    private void requireConfigured(Enterprise enterprise) {
        if (!properties.isEnabled()) throw new ServiceException("企宗电子签未启用");
        if (blank(properties.getAppKey()) || blank(properties.getAppSecret())) throw new ServiceException("企宗 app_key/app_secret 未配置");
        if (blank(enterprise.organizationOpenId()) || blank(enterprise.operatorOpenId())
            || blank(enterprise.organizationName())) throw new ServiceException("企宗主体、经办人或企业名称配置不完整");
    }

    private Map<String, Object> agent(Enterprise enterprise) {
        return Map.of("organizationOpenId", enterprise.organizationOpenId(),
            "operator", Map.of("openId", enterprise.operatorOpenId()));
    }

    private boolean isPromoter(DistContractSignRecord record, DistContractParticipant participant) {
        if (participant == null || !"organization".equalsIgnoreCase(participant.getParticipantType())) {
            return false;
        }
        if ("company".equalsIgnoreCase(participant.getParticipantRole())
            || "party_a_company".equalsIgnoreCase(participant.getParticipantRole())) {
            return true;
        }
        // 兼容后台自定义角色：只有冻结合同的甲方主体才是发起方，不能用 signOrder
        // 推断，否则双企业模板把乙方也排在第一位时会被错误标记为发起方。
        return record != null && record.getCompanyId() != null
            && Objects.equals(record.getCompanyId(), participant.getOrganizationId());
    }

    private void validateH5Url(String url) {
        java.net.URI uri;
        try { uri = java.net.URI.create(url); } catch (Exception exception) { throw new ServiceException("企宗 H5 地址格式无效"); }
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) throw new ServiceException("企宗 H5 地址必须使用 HTTPS");
        boolean allowed = properties.getH5AllowedHosts() != null && properties.getH5AllowedHosts().stream()
            .filter(value -> value != null && !value.isBlank())
            .map(value -> value.trim().toLowerCase(java.util.Locale.ROOT))
            .anyMatch(host -> uri.getHost().equalsIgnoreCase(host) || uri.getHost().toLowerCase(java.util.Locale.ROOT).endsWith("." + host));
        if (!allowed) throw new ServiceException("企宗 H5 地址不在白名单内");
    }

    private String firstResourceUrl(JsonNode resources) {
        for (JsonNode item : resources) {
            String url = firstNonBlank(text(item, "resourceUrl", null), text(item, "url", null));
            if (!blank(url)) return url;
        }
        return null;
    }

    private String firstTextFromArray(JsonNode array) {
        return array.isArray() && !array.isEmpty() ? array.get(0).asText(null) : null;
    }

    private String randomCustomerData() {
        byte[] value = new byte[32];
        new java.security.SecureRandom().nextBytes(value);
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    private String sha256(String value) {
        try { return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
            .digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception exception) { throw new ServiceException("无法生成企宗回调摘要"); }
    }

    private Long number(JsonNode node, String field, Long fallback) {
        JsonNode value = node.path(field);
        if (value.isNumber()) return value.asLong();
        if (value.isTextual()) try { return Long.parseLong(value.asText()); } catch (NumberFormatException ignored) { }
        return fallback;
    }

    private String text(JsonNode node, String field, String fallback) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() || value.asText().isBlank() ? fallback : value.asText().trim();
    }

    private String firstNonBlank(String first, String second) { return !blank(first) ? first : second; }
    private boolean blank(String value) { return value == null || value.isBlank(); }
    private String limit(String value, int max) { if (value == null) return ""; return value.length() <= max ? value : value.substring(0, max); }

    private record Enterprise(Long companyId, String organizationOpenId, String organizationName,
                              String operatorOpenId, String signerName, String signerMobile) { }
}
