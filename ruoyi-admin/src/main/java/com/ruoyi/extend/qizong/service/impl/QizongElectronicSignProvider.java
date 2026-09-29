package com.ruoyi.extend.qizong.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ruoyi.extend.qizong.config.QizongProperties;
import com.ruoyi.server.entity.domain.DistCompany;
import com.ruoyi.server.entity.domain.DistContractFlowConfig;
import com.ruoyi.server.entity.domain.DistContractFlowParticipant;
import com.ruoyi.server.entity.domain.DistContractParticipant;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.server.entity.domain.DistContractTemplate;
import com.ruoyi.server.entity.dto.ElectronicContractCallbackDTO;
import com.ruoyi.server.entity.dto.ElectronicContractParticipantCallbackDTO;
import com.ruoyi.server.entity.dto.QizongFlowQueryResult;
import com.ruoyi.server.mapper.DistCompanyMapper;
import com.ruoyi.server.exceptions.ElectronicSignFlowCreationException;
import com.ruoyi.server.provider.contract.ElectronicSignProvider;
import com.ruoyi.server.entity.vo.ElectronicSignTemplateVO;
import com.ruoyi.extend.qizong.service.QizongApiClient;
import com.ruoyi.extend.qizong.exception.QizongApiTransportException;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.stereotype.Service;
import lombok.extern.slf4j.Slf4j;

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
@Slf4j
public class QizongElectronicSignProvider implements ElectronicSignProvider {
    private static final String CODE = "qizong";
    private static final String FLOW_STATUS_EVENT = "FlowStatusChange";
    /** 企宗 FlowInfo.deadline 未传时默认一年；这里显式传值，避免不同部署环境出现不一致。 */
    private static final long DEFAULT_DEADLINE_SECONDS = 365L * 24L * 60L * 60L;
    private static final List<String> CALLBACK_STATUSES = List.of(
        "INIT", "PART", "ALL", "REJECT", "CANCEL", "WILLEXPIRE", "DEADLINE", "RELIEVED", "INVALID", "EXCEPTION");
    /** 企宗模板发起方填写控件支持的类型；图片和附件需要额外文件上传链路，本次明确拒绝。 */
    private static final List<String> UNSUPPORTED_FILE_COMPONENT_TYPES = List.of("FILL_IMAGE", "ATTACHMENT");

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

        // 企业自有应用未配置子公司 OpenId 时，企宗默认使用应用所属企业；此时没有可供
        // organizationIdentityInfo 查询的指定企业标识，改由经办人身份和可用印章共同校验。
        if (!blank(enterprise.organizationOpenId())) {
            // 企业自有应用只能查询应用所属企业。organizationopenId 是集团子企业代发时的
            //身份选择参数;当前总部自有应用携带它会让企宗按子企业查找，进而报“企业不存在”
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
     * <p>查询结果中的 {@code available} 是模板自身的启停状态；历史响应中缺失该字段时才
     * 兼容使用 {@code templateType.typeStatus}。不能只因为模板 ID 存在就允许发起。
     * 启用状态的判断集中在 {@link #queryTemplate}，
     * 这样主体校验、流程校验和后台角色查询都会使用同一条规则。</p>
     */
    @Override
    public ElectronicSignTemplateVO describeTemplates(DistCompany company, String templateId) {
        Enterprise enterprise = resolveEnterprise(company, null);
        requireConfigured(enterprise);
        JsonNode template = queryTemplate(enterprise, templateId);
        List<ElectronicSignTemplateVO.RoleVO> roles = new ArrayList<>();
        JsonNode recipients = template.path("recipients");
        if (recipients.isArray()) {
            for (JsonNode recipient : recipients) {
                roles.add(new ElectronicSignTemplateVO.RoleVO(
                    text(recipient, "recipientId", ""),
                    text(recipient, "recipientType", ""),
                    text(recipient, "roleName", ""),
                    recipient.path("routingOrder").isNumber()
                        ? recipient.path("routingOrder").asInt() : null,
                    isPromoterFlag(recipient.path("isPromoter"))));
            }
        }
        return new ElectronicSignTemplateVO(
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
        if (record != null && !blank(record.getProviderFlowId())) {
            throw new ServiceException("当前合同已经存在企宗流程，禁止重复发起");
        }
        if (blank(record.getTemplateCode())) throw new ServiceException("当前合同尚未配置企宗模板 ID");
        String customerData = randomCustomerData();
        boolean createRequestStarted = false;
        boolean createResponseReceived = false;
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
            JsonNode remoteTemplate = queryTemplate(enterprise, record.getTemplateCode());
            verifyTemplate(remoteTemplate, frozenTemplate);
            verifyMappedComponents(remoteTemplate, record);
            Map<String, Object> flowInfo = new LinkedHashMap<>();
            flowInfo.put("flowName", limit(record.getContractTitle(), 200));
            flowInfo.put("flowCode", limit(record.getContractNo(), 200));
            flowInfo.put("templateId", record.getTemplateCode());
            flowInfo.put("flowDescription", limit(record.getContractTitle(), 1000));
            applyFrozenFlowOptions(record, flowInfo);
            flowInfo.put("components", buildComponents(record, remoteTemplate));
            flowInfo.put("flowApproverInfo", buildApprovers(record, participants));
            flowInfo.put("customerData", customerData);
            flowInfo.put("autoCancel", true);

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("agent", agent(enterprise));
            payload.put("flowInfo", flowInfo);
            payload.put("needPreview", false);
            createRequestStarted = true;
            JsonNode response = apiClient.call("CreateFlowsByTemplates", payload);
            createResponseReceived = true;
            JsonNode data = apiClient.data(response);
            record.setProviderRequestId(text(data, "requestId", text(response, "requestId", null)));
            String flowId = requireSingleFlowId(data.path("flowIds"));
            record.setProviderFlowId(flowId);
            record.setProviderStatus("INIT");
            record.setProviderCallbackCustomerDataHash(sha256(customerData));
            return flowId;
        } catch (QizongApiTransportException exception) {
            throw new ElectronicSignFlowCreationException("企宗创建合同流程的网络结果未知："
                + exception.getMessage(), record.getProviderFlowId(), record.getProviderRequestId(),
                createRequestStarted, exception);
        } catch (ServiceException exception) {
            throw new ElectronicSignFlowCreationException("企宗创建合同流程失败：" + exception.getMessage(),
                record.getProviderFlowId(), record.getProviderRequestId(), createResponseReceived, exception);
        } catch (Exception exception) {
            throw new ElectronicSignFlowCreationException("构造企宗合同流程请求失败：" + exception.getMessage(),
                record.getProviderFlowId(), record.getProviderRequestId(), createResponseReceived, exception);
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
        ElectronicSignTemplateVO description = describeTemplates(company, templateId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("templateId", description.templateId());
        result.put("templateName", description.templateName());
        result.put("templateVersion", description.templateVersion());
        List<Map<String, Object>> recipients = new ArrayList<>();
        for (ElectronicSignTemplateVO.RoleVO recipient : description.roles()) {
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

    /**
     * 后台模板配置页直接查询企宗 DescribeTemplates。企宗保留签署流程的唯一事实来源，
     * 本系统只转换为可选择的模板、角色和控件信息，不保存或生成流程配置。
     */
    public Map<String, Object> describeRemoteTemplates(DistCompany company, String templateId,
                                                        Integer offset, Integer limit) {
        Enterprise enterprise = resolveEnterprise(company, null);
        requireConfigured(enterprise);
        int safeOffset = offset == null ? 0 : Math.max(0, offset);
        int safeLimit = limit == null ? 20 : Math.min(100, Math.max(1, limit));
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("agent", agent(enterprise));
        if (!blank(templateId)) payload.put("templateId", templateId.trim());
        payload.put("queryAllComponents", true);
        payload.put("offset", safeOffset);
        payload.put("limit", safeLimit);
        JsonNode response = apiClient.call("DescribeTemplates", payload);
        JsonNode data = apiClient.data(response);
        JsonNode templates = data.isArray() ? data : data.path("templateInfo");
        List<Map<String, Object>> items = new ArrayList<>();
        if (templates.isArray()) {
            for (JsonNode template : templates) items.add(toRemoteTemplate(template));
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("offset", safeOffset);
        result.put("limit", safeLimit);
        result.put("requestId", firstNonBlank(text(data, "requestId", null), text(response, "requestId", null)));
        result.put("templates", items);
        return result;
    }

    @Override
    public String createMiniProgramPath(DistContractSignRecord record, DistContractParticipant participant) {
        Enterprise enterprise = resolveEnterprise(null, record);
        requireConfigured(enterprise);
        if (blank(record.getProviderFlowId())) throw new ServiceException("企宗流程编号不能为空");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("agent", agent(enterprise));
        payload.put("flowIds", List.of(record.getProviderFlowId()));
        // 原生 App 直接打开企宗 WEIXINAPP 短链接，避免 5+ launchMiniProgram 对
        // originalId/path/type 的版本差异校验导致微信返回 bad_param。
        payload.put("endpoint", "WEIXINAPP");
        payload.put("generateType", "ALL");
        JsonNode response = apiClient.call("CreateSignUrls", payload);
        JsonNode data = apiClient.data(response);
        JsonNode links = data.path("signUrlInfos");
        JsonNode selected = selectSignUrl(links, participant);
        String path = selected == null ? null : firstNonBlank(
            text(selected, "path", null),
            text(selected, "miniProgramPath", null),
            text(selected, "signPath", null),
            text(selected, "signUrl", null));
        log.debug("企宗签署入口已生成：contractId={}, flowId={}, requestId={}, linkCount={}, selected={}, pathType={}, pathLength={}, errorCount={}",
            record.getId(), record.getProviderFlowId(), firstNonBlank(text(data, "requestId", null), text(response, "requestId", null)),
            links.isArray() ? links.size() : 0, selected != null, pathType(path), path == null ? 0 : path.length(),
            data.path("errorMessages").isArray() ? data.path("errorMessages").size() : 0);
        if (blank(path)) throw new ServiceException("企宗未返回小程序签署路径");
        path = normalizeMiniProgramPath(path);
        log.debug("企宗签署路径已规范化：contractId={}, flowId={}, normalizedPathType={}, pathPrefix={}",
            record.getId(), record.getProviderFlowId(), pathType(path), pathPrefix(path));
        validateMiniProgramPath(path);
        return path;
    }

    @Override
    public String createReadOnlyPreviewUrl(DistContractSignRecord record, DistContractParticipant participant) {
        Enterprise enterprise = resolveEnterprise(null, record);
        requireConfigured(enterprise);
        if (blank(record.getProviderFlowId())) throw new ServiceException("企宗流程编号不能为空");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("agent", agent(enterprise));
        payload.put("flowId", record.getProviderFlowId());
        // urlType=1 是企宗提供的纯预览类型。禁止复用 urlType=0 的签署链接，防止只读入口获得签署能力。
        payload.put("urlType", 1);
        JsonNode data = apiClient.data(apiClient.call("ChannelCreateFlowSignUrl", payload));
        JsonNode links = data.path("flowApproverUrlInfos");
        if (!links.isArray()) links = data.path("FlowApproverUrlInfos");
        String url = null;
        if (links.isArray()) {
            for (JsonNode link : links) {
                url = firstNonBlank(text(link, "signUrl", null), text(link, "SignUrl", null));
                if (!blank(url)) break;
            }
        }
        if (blank(url)) throw new ServiceException("企宗未返回合同只读预览链接");
        return url;
    }

    /**
     * 按已知 FlowId 查询流程当前状态。该接口不会搜索其它企宗合同，只能查询当前主体创建的流程。
     * 响应中的 CustomerData 只供本地计算摘要，以便后续回调仍可安全关联，不返回给管理端。
     */
    public QizongFlowQueryResult describeFlowDetailInfo(DistContractSignRecord record, String flowId) {
        Enterprise enterprise = resolveEnterprise(null, record);
        requireConfigured(enterprise);
        if (blank(flowId)) throw new ServiceException("企宗流程编号不能为空");
        JsonNode response = apiClient.call("DescribeFlowDetailInfo", Map.of(
            "agent", agent(enterprise), "flowIds", List.of(flowId.trim())));
        JsonNode data = apiClient.data(response);
        JsonNode flowInfos = firstArray(data, "flowInfo", "FlowInfo");
        JsonNode flow = null;
        if (flowInfos.isArray()) {
            for (JsonNode candidate : flowInfos) {
                if (Objects.equals(flowId.trim(), firstNonBlank(
                        text(candidate, "flowId", null), text(candidate, "FlowId", null)))) {
                    flow = candidate;
                    break;
                }
            }
        }
        if (flow == null) throw new ServiceException("企宗未返回指定流程，请检查 FlowId 或主体权限");

        String responseTenant = firstNonBlank(
            text(data, "proxyOrganizationOpenId", null), text(data, "ProxyOrganizationOpenId", null));
        if (!blank(responseTenant) && !Objects.equals(responseTenant, enterprise.organizationOpenId())) {
            throw new ServiceException("企宗查询流程所属企业与合同主体不一致");
        }
        QizongFlowQueryResult result = new QizongFlowQueryResult();
        result.setFlowId(flowId.trim());
        result.setFlowName(firstNonBlank(text(flow, "flowName", null), text(flow, "FlowName", null)));
        result.setFlowStatus(firstNonBlank(text(flow, "flowStatus", null), text(flow, "FlowStatus", null)));
        result.setFlowMessage(firstNonBlank(text(flow, "flowMessage", null), text(flow, "FlowMessage", null)));
        result.setApplicationId(firstNonBlank(text(data, "applicationId", null), text(data, "ApplicationId", null)));
        result.setProxyOrganizationOpenId(responseTenant);
        result.setCustomerData(firstNonBlank(text(flow, "customerData", null), text(flow, "CustomerData", null),
            text(flow, "customData", null), text(flow, "CustomData", null)));
        long createOn = firstLong(flow, "createOn", "CreateOn");
        result.setCreatedAt(createOn > 0 ? createOn : null);
        result.setRequestId(firstNonBlank(text(data, "requestId", null), text(data, "RequestId", null),
            text(response, "requestId", null), text(response, "RequestId", null)));
        JsonNode approvers = firstArray(flow, "flowApproverInfos", "FlowApproverInfos");
        if (approvers.isArray()) {
            for (JsonNode approver : approvers) {
                ElectronicContractParticipantCallbackDTO participant = new ElectronicContractParticipantCallbackDTO();
                participant.setParticipantId(firstNonBlank(
                    text(approver, "recipientId", null), text(approver, "RecipientId", null)));
                participant.setProviderRoleName(firstNonBlank(
                    text(approver, "approverRoleName", null), text(approver, "ApproverRoleName", null)));
                participant.setParticipantName(firstNonBlank(
                    text(approver, "approveName", null), text(approver, "ApproveName", null),
                    text(approver, "name", null), text(approver, "Name", null)));
                participant.setParticipantMobile(firstNonBlank(
                    text(approver, "mobile", null), text(approver, "Mobile", null),
                    text(approver, "phoneNumber", null), text(approver, "PhoneNumber", null)));
                participant.setParticipantOrganizationName(firstNonBlank(
                    text(approver, "organizationName", null), text(approver, "OrganizationName", null),
                    text(approver, "proxyOrganizationName", null), text(approver, "ProxyOrganizationName", null)));
                participant.setParticipantOrganizationOpenId(firstNonBlank(
                    text(approver, "proxyOrganizationOpenId", null), text(approver, "ProxyOrganizationOpenId", null)));
                participant.setCallbackShowStatus(firstNonBlank(
                    text(approver, "approveStatus", null), text(approver, "ApproveStatus", null)));
                participant.setCallbackMessage(firstNonBlank(
                    text(approver, "approveMessage", null), text(approver, "ApproveMessage", null)));
                long approveTime = firstLong(approver, "approveTime", "ApproveTime");
                participant.setOccurredAt(approveTime > 0 ? approveTime : null);
                // 查询接口 SignOrder 与本地参与方表的顺序编号未必同制式；状态合并按 RecipientId 对齐。
                String type = firstNonBlank(text(approver, "approveType", null), text(approver, "ApproveType", null),
                    text(approver, "approverType", null), text(approver, "ApproverType", null));
                participant.setApproverType("ORGANIZATION".equalsIgnoreCase(type) ? 0
                    : ("PERSON".equalsIgnoreCase(type) ? 1 : null));
                result.getParticipants().add(participant);
            }
        }
        return result;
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
            callback.setRawBodySha256(callbackDigest(root));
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
            if (blank(callback.getCustomerData())) throw new ServiceException("企宗回调缺少 customerData");
            String flowStatus = callback.getFlowStatus();
            if (blank(flowStatus)
                || !CALLBACK_STATUSES.contains(flowStatus.toUpperCase(java.util.Locale.ROOT))) {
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
        JsonNode flow = null;
        for (JsonNode item : flows) {
            if (Objects.equals(record.getProviderFlowId(), text(item, "flowId", null))) {
                flow = item;
                break;
            }
        }
        if (flow == null) return null;
        JsonNode resources = flow.path("resourceUrlInfos");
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
        JsonNode template = null;
        for (JsonNode candidate : templates) {
            if (Objects.equals(templateId, text(candidate, "templateId", null))) {
                template = candidate;
                break;
            }
        }
        // 即使查询参数携带 templateId，也不能假定供应商返回集合第一项就是目标模板；
        // 精确匹配可避免错误模板的角色和控件被用于创建合同。
        if (template == null) throw new ServiceException("企宗模板查询结果与请求模板 ID 不匹配：" + templateId);
        if (!isTemplateEnabled(template)) {
            throw new ServiceException("企宗模板未启用或模板可用状态未知：" + templateId);
        }
        return template;
    }

    private boolean isIntegerOne(JsonNode value) {
        return value != null && ((value.isIntegralNumber() && value.asInt() == 1)
            || (value.isTextual() && "1".equals(value.asText().trim())));
    }

    /**
     * 企宗回调顶层 count 表示本次投递的重试次数，会随同一 msgId 的重试变化；
     * 它不属于签署事件正文，不能参与消息幂等摘要。
     */
    private String callbackDigest(JsonNode root) {
        JsonNode normalized = root.deepCopy();
        if (normalized instanceof ObjectNode object) {
            object.remove("count");
        }
        try {
            return sha256(objectMapper.writeValueAsString(normalized));
        } catch (Exception exception) {
            throw new ServiceException("计算企宗回调摘要失败");
        }
    }

    /**
     * 仅使用模板自身的可用状态。企宗交付文档中的 TemplateInfo 未定义模板启停字段，
     * templateType.typeStatus 是“模板分类”的状态，不能据此否定一个实际已启用的模板。
     * 供应商未返回 available 时，将模板是否可发起交由 CreateFlowsByTemplates 最终裁决；
     * 只有明确返回非 1 的模板可用状态才在本地提前拦截。
     */
    private boolean isTemplateEnabled(JsonNode template) {
        JsonNode available = template.get("available");
        if (available == null) {
            // 兼容部分网关返回的首字母大写字段。
            available = template.get("Available");
        }
        if (available != null && !available.isNull()) {
            return isIntegerOne(available);
        }
        return true;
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

    /**
     * 模板发起方控件必须来自企宗当前模板，不能把已经删除或改名的旧控件继续发送给供应商。
     * 企宗的 DescribeTemplates 在 queryAllComponents=true 时会返回 components 和
     * signComponents；这里仅校验本系统主动填充的控件，不把签署区误当成业务字段。
     */
    private void verifyMappedComponents(JsonNode template, DistContractSignRecord record) {
        if (record == null) return;
        try {
            JsonNode mappings = blank(record.getTemplateFieldMappingSnapshot())
                ? objectMapper.createArrayNode() : objectMapper.readTree(record.getTemplateFieldMappingSnapshot());
            if (!mappings.isArray()) throw new ServiceException("企宗模板字段映射快照格式无效");
            for (JsonNode mapping : mappings) {
                if (!isEnabled(mapping.path("enabled"))) continue;
                String key = firstNonBlank(text(mapping, "componentId", null),
                    text(mapping, "componentName", null));
                JsonNode anyComponent = findAnyComponent(template, key);
                if (isSigningComponent(anyComponent) || isParticipantOwnedComponent(template, anyComponent, record)) {
                    // 历史合同可能把签署方控件误存进字段映射；这些控件不属于发起方填写参数
                    // 直接忽略该旧映射，避免把它作为普通 components 发给企宗。
                    continue;
                }
                JsonNode component = findPromoterComponent(template, key, record);
                if (blank(key) || component == null) {
                    throw new ServiceException("企宗模板缺少配置的填写控件：" + key);
                }
                validateMappedComponentType(component, mapping, key);
            }
            JsonNode remoteComponents = template.path("components");
            if (remoteComponents.isArray()) {
                for (JsonNode component : remoteComponents) {
                    if (!isComponentRequired(component) || isSigningComponent(component)
                        || isParticipantOwnedComponent(template, component, record)) continue;
                    String key = firstNonBlank(text(component, "componentId", null),
                        text(component, "componentName", null));
                    JsonNode mapping = findEnabledMapping(mappings, component);
                    if (mapping == null) {
                        throw new ServiceException("企宗模板必填控件未配置映射：" + key);
                    }
                    // 必填属性以企宗当前模板为准。后台映射的 required 是本地附加约束，
                    // 旧合同快照为 false 时也不能阻止已映射的远端必填控件发起签署。
                }
            }
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ServiceException("企宗模板字段映射快照格式无效");
        }
    }

    /** 业务字段只能绑定发起方 components，不能误把签署区 signComponents 当成填充控件。 */
    private JsonNode findPromoterComponent(JsonNode template, String key, DistContractSignRecord record) {
        if (blank(key)) return null;
        JsonNode components = template.path("components");
        if (!components.isArray()) return null;
        for (JsonNode component : components) {
            if (Objects.equals(key, text(component, "componentId", null))
                || Objects.equals(key, text(component, "componentName", null))) {
                if (isSigningComponent(component) || isParticipantOwnedComponent(template, component, record)) return null;
                return component;
            }
        }
        return null;
    }

    /** 按模板控件 ID 或名称查找，随后根据签署方归属决定是否由发起方填写。 */
    private JsonNode findAnyComponent(JsonNode template, String key) {
        if (blank(key)) return null;
        JsonNode components = template.path("components");
        if (!components.isArray()) return null;
        for (JsonNode component : components) {
            if (Objects.equals(key, text(component, "componentId", null))
                || Objects.equals(key, text(component, "componentName", null))) return component;
        }
        return null;
    }

    /** 签署控件不作为发起方填写控件提交。 */
    private boolean isSigningComponent(JsonNode component) {
        String type = text(component, "componentType", "").toUpperCase(Locale.ROOT);
        return type.startsWith("SIGN_") || "SIGNATURE".equals(type);
    }

    /**
     * 模板中的 PROMOTER 是独立角色，不能用本地企业签署角色 ID 直接判断控件归属。
     * FlowInfo.components 只允许填写发起方控件；其他签署方的填写控件在签署阶段处理。
     */
    private boolean isParticipantOwnedComponent(JsonNode template, JsonNode component,
                                                DistContractSignRecord record) {
        if (component == null) return false;
        String recipientId = text(component, "componentRecipientId", null);
        if (blank(recipientId)) return false;
        if (Objects.equals(recipientId, text(template.path("promoter"), "recipientId", null))) return false;
        JsonNode recipients = template.path("recipients");
        if (!recipients.isArray()) throw new ServiceException("企宗模板缺少控件归属角色列表：" + recipientId);
        for (JsonNode recipient : recipients) {
            if (!Objects.equals(recipientId, text(recipient, "recipientId", null))) continue;
            String type = text(recipient, "recipientType", "").toUpperCase(Locale.ROOT);
            if ("PROMOTER".equals(type)) return false;
            JsonNode promoterFlag = recipient.get("isPromoter");
            if (promoterFlag != null && !promoterFlag.isNull()) return !isPromoterFlag(promoterFlag);
            if ("ENTERPRISE".equals(type) || "INDIVIDUAL".equals(type)) return true;
            return record == null || !Objects.equals(recipientId, record.getOrganizationRoleKey());
        }
        // 企宗文档将 Promoter 与 Recipients 分开描述；未列入签署方列表的控件归发起方填写。
        return false;
    }

    private JsonNode findEnabledMapping(JsonNode mappings, JsonNode component) {
        if (mappings == null || !mappings.isArray()) return null;
        String componentId = text(component, "componentId", null);
        String componentName = text(component, "componentName", null);
        for (JsonNode mapping : mappings) {
            if (!isEnabled(mapping.path("enabled"))) continue;
            if (Objects.equals(componentId, text(mapping, "componentId", null))
                || Objects.equals(componentName, text(mapping, "componentName", null))
                || Objects.equals(componentId, text(mapping, "componentName", null))
                || Objects.equals(componentName, text(mapping, "componentId", null))) {
                return mapping;
            }
        }
        return null;
    }

    private void validateMappedComponentType(JsonNode component, JsonNode mapping, String key) {
        String componentType = text(component, "componentType", null);
        if (blank(componentType)) {
            throw new ServiceException("企宗模板控件类型缺失：" + key);
        }
        String normalizedType = componentType.toUpperCase(Locale.ROOT);
        if (mapping.hasNonNull("optionMappings") && !mapping.path("optionMappings").asText().isBlank()) {
            if (!"SELECTOR".equals(normalizedType)) {
                throw new ServiceException("单选选项映射只能用于企宗 SELECTOR 控件：" + key);
            }
            return;
        }
        if (UNSUPPORTED_FILE_COMPONENT_TYPES.contains(normalizedType)) {
            throw new ServiceException("企宗模板图片或附件控件暂不支持自动填充：" + key);
        }
        String valueType = text(mapping, "valueType", "TEXT").toUpperCase(Locale.ROOT);
        String transformType = text(mapping, "transformType", "TEXT").toUpperCase(Locale.ROOT);
        switch (normalizedType) {
            case "CHECK_BOX" -> {
                if (!"BOOLEAN".equals(valueType) || !"BOOLEAN".equals(transformType)) {
                    throw new ServiceException("企宗勾选控件必须使用布尔字段映射：" + key);
                }
            }
            case "DATE" -> {
                if (!"DATE".equals(valueType) && !"DATE".equals(transformType)) {
                    throw new ServiceException("企宗日期控件必须使用日期字段映射：" + key);
                }
            }
            case "SELECTOR", "DISTRICT" -> {
                if (!"TEXT".equals(valueType) || !"TEXT".equals(transformType)) {
                    throw new ServiceException("企宗选择器或行政区划控件必须使用文本字段映射：" + key);
                }
            }
            case "TEXT", "MULTI_LINE_TEXT" -> {
                // 数字、金额、布尔和日期最终均按企宗要求转换为字符串，文本控件可以承载这些展示值。
            }
            default -> throw new ServiceException("企宗模板控件类型不支持：" + componentType + "（" + key + "）");
        }
    }

    private boolean isComponentRequired(JsonNode component) {
        JsonNode value = firstPresent(component, "componentRequired", "required", "isRequired", "mustFill");
        if (value == null || value.isNull()) return false;
        if (value.isBoolean()) return value.asBoolean();
        if (value.isNumber()) return value.asInt() != 0;
        String text = value.asText();
        return "1".equals(text) || "true".equalsIgnoreCase(text) || "yes".equalsIgnoreCase(text);
    }

    private JsonNode firstPresent(JsonNode node, String... names) {
        if (node == null || names == null) return null;
        for (String name : names) {
            JsonNode value = node.get(name);
            if (value != null && !value.isNull()) return value;
        }
        return null;
    }

    private boolean isEnabled(JsonNode value) {
        if (value == null || value.isMissingNode() || value.isNull()) return true;
        if (value.isBoolean()) return value.asBoolean();
        if (value.isNumber()) return value.asInt() != 0;
        String text = value.asText();
        return !"0".equals(text) && !"false".equalsIgnoreCase(text)
            && !"no".equalsIgnoreCase(text);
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
            requireOrganizationSignerConfiguration(company);
            approver.put("organizationName", firstNonBlank(company.getQizongOrganizationName(), company.getCompanyName()));
            if (!blank(company.getQizongOrganizationOpenId())) {
                approver.put("organizationOpenId", company.getQizongOrganizationOpenId());
            }
            approver.put("openId", company.getQizongOperatorOpenId());
            approver.put("phoneNumber", company.getQizongSignerMobile().trim());
            approver.put("approveName", company.getQizongSignerName().trim());
        } else if (blank(participant.getParticipantMobile())) {
            throw new ServiceException("个人签署参与方手机号不能为空");
        }
        return approver;
    }

    /**
     * 企宗的企业参与方必须同时具备主体、经办人、企业签署人和印章配置。
     * 不能因为角色键存在就把公司名称或空手机号当作企业签署人发送给供应商，
     * 双企业模板尤其要对甲乙双方分别执行这项检查。
     */
    private void requireOrganizationSignerConfiguration(DistCompany company) {
        if (!"ready".equals(company.getQizongStatus())
            || blank(company.getQizongOperatorOpenId())
            || blank(company.getQizongSignerName())
            || blank(company.getQizongSignerMobile())
            || blank(company.getQizongSealId())) {
            throw new ServiceException("企宗企业参与方主体、经办人、签署人或印章配置未就绪");
        }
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

    private List<Map<String, Object>> buildComponents(DistContractSignRecord record, JsonNode remoteTemplate) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (blank(record.getContentSnapshot())) return result;
        try {
            JsonNode snapshot = objectMapper.readTree(record.getContentSnapshot());
            JsonNode mappings = blank(record.getTemplateFieldMappingSnapshot()) ? null
                : objectMapper.readTree(record.getTemplateFieldMappingSnapshot());
            if (mappings == null || !mappings.isArray()) return result;
            for (JsonNode mapping : mappings) {
                if (!isEnabled(mapping.path("enabled"))) continue;
                String key = firstNonBlank(text(mapping, "componentId", null), text(mapping, "componentName", null));
                String sourceKey = text(mapping, "sourceKey", null);
                if (blank(key)) throw new ServiceException("企宗模板字段映射缺少控件 ID");
                JsonNode anyComponent = findAnyComponent(remoteTemplate, key);
                if (isSigningComponent(anyComponent) || isParticipantOwnedComponent(remoteTemplate, anyComponent, record)) {
                    continue;
                }
                JsonNode remoteComponent = findPromoterComponent(remoteTemplate, key, record);
                boolean required = mapping.path("required").asBoolean(false)
                    || isComponentRequired(remoteComponent);
                JsonNode value = mapping.hasNonNull("dateRuleId")
                    ? snapshot.path("relativeDates").path(mapping.get("dateRuleId").asText())
                        .path(text(mapping, "datePart", "FULL_DATE"))
                    : (!blank(sourceKey) ? snapshot.get(sourceKey) : null);
                String optionMappings = text(mapping, "optionMappings", null);
                boolean optionMode = !blank(optionMappings);
                if (value == null || value.isMissingNode() || value.isNull() || value.isContainerNode()
                    || (value.isTextual() && value.asText().isBlank())) {
                    String defaultValue = text(mapping, "defaultValue", null);
                    if (!optionMode && !blank(defaultValue)) {
                        value = objectMapper.getNodeFactory().textNode(defaultValue);
                    }
                }
                if (value == null || value.isMissingNode() || value.isNull() || value.isContainerNode()
                    || (value.isTextual() && value.asText().isBlank())) {
                    if (required || optionMode) {
                        String recordHint = firstNonBlank(record.getContractNo(),
                            record.getId() == null ? null : String.valueOf(record.getId()));
                        String detail = "控件=" + key
                            + (blank(sourceKey) ? "，未配置业务字段" : "，业务字段=" + sourceKey)
                            + "，合同=" + (recordHint == null ? "" : recordHint)
                            + "。请配置有值的业务字段或固定值；历史合同需重新生成业务快照";
                        throw new ServiceException(optionMode
                            ? "企宗单选控件缺少业务值：" + detail : "企宗模板必填控件缺少业务值：" + detail);
                    }
                    continue;
                }
                String componentValue;
                if (optionMode) {
                    if (remoteComponent == null || !"SELECTOR".equalsIgnoreCase(text(remoteComponent, "componentType", ""))) {
                        throw new ServiceException("单选选项映射只能用于企宗 SELECTOR 控件：" + key);
                    }
                    componentValue = resolveOptionValue(value, optionMappings, key);
                } else {
                    componentValue = transformComponentValue(value, mapping, key);
                }
                Map<String, Object> component = new LinkedHashMap<>();
                String componentId = text(mapping, "componentId", null);
                if (!blank(componentId)) component.put("componentId", componentId);
                else component.put("componentName", key);
                component.put("componentValue", componentValue);
                result.add(component);
            }
            return result;
        } catch (ServiceException exception) {
            throw exception;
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
            try {
                return LocalDate.parse(normalized, DateTimeFormatter.ofPattern("yyyy年MM月dd日"))
                    .format(DateTimeFormatter.ofPattern("yyyy年MM月dd日"));
            } catch (DateTimeParseException ignored) {
                throw new ServiceException("企宗模板日期控件值无效：" + componentKey);
            }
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
        if (blank(enterprise.operatorOpenId()) || blank(enterprise.organizationName())) {
            throw new ServiceException("企宗经办人或企业名称配置不完整");
        }
    }

    private Map<String, Object> agent(Enterprise enterprise) {
        Map<String, Object> agent = new LinkedHashMap<>();
        /*
         * 企宗未传 organizationOpenId 时会按应用所属企业查询。后台按“公司主体”查询
         * 模板时必须透传该主体的 OpenId，否则子公司模板会被错误查询为总公司模板。
         * 空值仍不传，保留应用所属企业的官方默认行为。
         */
        if (!blank(enterprise.organizationOpenId())) {
            agent.put("organizationOpenId", enterprise.organizationOpenId());
        }
        agent.put("operator", Map.of("openId", enterprise.operatorOpenId()));
        return agent;
    }

    private String resolveOptionValue(JsonNode value, String optionMappings, String componentKey) {
        if (!value.isValueNode() || value.asText().isBlank()) {
            throw new ServiceException("企宗单选控件业务值无效：" + componentKey);
        }
        try {
            JsonNode options = objectMapper.readTree(optionMappings);
            if (!options.isArray()) throw new ServiceException("企宗单选选项映射快照格式无效：" + componentKey);
            String sourceValue = value.asText();
            for (JsonNode option : options) {
                if (Objects.equals(sourceValue, text(option, "sourceValue", null))) {
                    String optionName = text(option, "optionName", null);
                    if (blank(optionName)) throw new ServiceException("企宗单选目标选项名称为空：" + componentKey);
                    return optionName;
                }
            }
            throw new ServiceException("企宗单选业务值未配置选项映射：" + componentKey + "（" + sourceValue + "）");
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ServiceException("企宗单选选项映射快照格式无效：" + componentKey);
        }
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

    private void validateMiniProgramPath(String path) {
        String value = path == null ? "" : path.trim();
        if (value.isEmpty() || value.chars().anyMatch(Character::isWhitespace)
            || (!value.startsWith("pages/") && !value.matches("(?i)^https?://.+"))) {
            throw new ServiceException("企宗返回的小程序签署路径无效");
        }
    }

    /** 企宗部分网关会把 APP path 返回为 URL 编码文本；微信 SDK 需要真实小程序路径。 */
    private String normalizeMiniProgramPath(String path) {
        String value = path == null ? "" : path.trim();
        for (int i = 0; i < 2 && value.indexOf('%') >= 0; i++) {
            try {
                // URLDecoder 按表单规则会把签署凭证中的 '+' 变成空格；路径参数中应保留原字符。
                String decoded = java.net.URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8);
                if (decoded.equals(value)) break;
                value = decoded.trim();
            } catch (IllegalArgumentException ignored) {
                break;
            }
        }
        while (value.startsWith("/")) value = value.substring(1);
        return value;
    }

    private String pathType(String path) {
        if (blank(path)) return "blank";
        if (path.matches("(?i)^https?://.*")) return "http-url";
        if (path.indexOf('%') >= 0) return "encoded";
        return path.startsWith("pages/") ? "mini-program" : "other";
    }

    private String pathPrefix(String path) {
        if (blank(path)) return "";
        String value = path.trim();
        int queryIndex = value.indexOf('?');
        return value.substring(0, Math.min(queryIndex < 0 ? value.length() : queryIndex, 80));
    }

    private String firstResourceUrl(JsonNode resources) {
        for (JsonNode item : resources) {
            String url = firstNonBlank(text(item, "resourceUrl", null), text(item, "url", null));
            if (blank(url)) continue;
            String type = firstNonBlank(text(item, "resourceType", null),
                firstNonBlank(text(item, "contentType", null), text(item, "mimeType", null)));
            String fileName = firstNonBlank(text(item, "fileName", null), text(item, "resourceName", null));
            String normalizedUrl = url.toLowerCase(Locale.ROOT).split("[?#]", 2)[0];
            boolean pdf = "application/pdf".equalsIgnoreCase(type)
                || "pdf".equalsIgnoreCase(type)
                || (!blank(fileName) && fileName.toLowerCase(Locale.ROOT).endsWith(".pdf"))
                || normalizedUrl.endsWith(".pdf");
            if (pdf) return url;
        }
        return null;
    }

    private String requireSingleFlowId(JsonNode array) {
        if (array == null || !array.isArray() || array.size() != 1) {
            int count = array != null && array.isArray() ? array.size() : 0;
            throw new ServiceException("企宗创建流程返回 flowId 数量异常：" + count);
        }
        String flowId = array.get(0).isTextual() ? array.get(0).asText().trim() : null;
        if (blank(flowId)) throw new ServiceException("企宗创建流程返回的 flowId 为空");
        return flowId;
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

    private JsonNode firstArray(JsonNode node, String... fields) {
        for (String field : fields) {
            JsonNode value = node == null ? null : node.get(field);
            if (value != null && value.isArray()) return value;
        }
        return com.fasterxml.jackson.databind.node.MissingNode.getInstance();
    }

    private long firstLong(JsonNode node, String... fields) {
        for (String field : fields) {
            Long value = number(node, field, null);
            if (value != null) return value;
        }
        return 0L;
    }

    private String text(JsonNode node, String field, String fallback) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() || value.asText().isBlank() ? fallback : value.asText().trim();
    }

    private String firstNonBlank(String... values) {
        for (String value : values) if (!blank(value)) return value;
        return null;
    }

    private Map<String, Object> toRemoteTemplate(JsonNode template) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("templateId", text(template, "templateId", null));
        result.put("templateName", text(template, "templateName", null));
        result.put("templateVersion", text(template, "templateVersion", null));
        result.put("enabled", isTemplateEnabled(template));
        result.put("recipients", remoteRecipients(template.path("recipients")));
        result.put("components", remoteComponents(template.path("components")));
        result.put("signComponents", remoteComponents(template.path("signComponents")));
        return result;
    }

    private List<Map<String, Object>> remoteRecipients(JsonNode recipients) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (!recipients.isArray()) return result;
        for (JsonNode recipient : recipients) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("recipientId", text(recipient, "recipientId", null));
            item.put("recipientType", text(recipient, "recipientType", null));
            item.put("roleName", text(recipient, "roleName", null));
            item.put("routingOrder", recipient.path("routingOrder").isNumber()
                ? recipient.path("routingOrder").asInt() : null);
            item.put("isPromoter", isPromoterFlag(recipient.path("isPromoter")));
            result.add(item);
        }
        return result;
    }

    private List<Map<String, Object>> remoteComponents(JsonNode components) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (!components.isArray()) return result;
        for (JsonNode component : components) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("componentId", text(component, "componentId", null));
            item.put("componentName", text(component, "componentName", null));
            item.put("componentType", text(component, "componentType", null));
            item.put("componentRecipientId", text(component, "componentRecipientId", null));
            item.put("required", isComponentRequired(component));
            result.add(item);
        }
        return result;
    }
    private boolean blank(String value) { return value == null || value.isBlank(); }
    private String limit(String value, int max) { if (value == null) return ""; return value.length() <= max ? value : value.substring(0, max); }

    private record Enterprise(Long companyId, String organizationOpenId, String organizationName,
                              String operatorOpenId, String signerName, String signerMobile) { }
}
