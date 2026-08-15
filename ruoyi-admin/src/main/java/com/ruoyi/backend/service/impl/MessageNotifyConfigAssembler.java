package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.entity.domain.DistMessageNotifyConfig;
import com.ruoyi.backend.entity.domain.DistMessageNotifyScene;
import com.ruoyi.backend.entity.domain.DistMessageNotifyTemplate;
import com.ruoyi.backend.entity.dto.DistMessageNotifyConfigDTO;
import com.ruoyi.backend.entity.dto.DistMessageNotifySceneDTO;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.config.WeChatProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 通知配置默认目录、兼容合并和持久化 DTO 清洗组件。 */
@Component
@RequiredArgsConstructor
class MessageNotifyConfigAssembler {

    private static final String CONFIG_DESCRIPTION =
        "统一维护订单、线索、售后、续保、佣金、提现、业绩、系统公告和权益九类消息的触达规则、文案模板与推送时机";
    private static final List<String> SCENE_ORDER = List.of(
        "order", "lead", "after_sale", "insurance_renewal", "commission", "withdrawal", "performance",
        "system_announcement", "benefit", "exception");
    private static final Map<String, String> BUSINESS_TYPE_CODE_MAP = Map.of(
        "withdrawal", "finance_withdrawal",
        "order", "trade_order",
        "lead", "sales_lead",
        "after_sale", "service_after_sale",
        "insurance_renewal", "insurance_policy",
        "commission", "finance_commission",
        "performance", "performance_report",
        "system_announcement", "system_notice",
        "benefit", "benefit_grant",
        "exception", "system_exception");
    private static final Map<String, String> SCENE_NAME_MAP = Map.of(
        "withdrawal", "提现申请",
        "order", "订单通知",
        "lead", "线索提醒",
        "after_sale", "售后通知",
        "insurance_renewal", "续保提醒",
        "commission", "佣金结算",
        "performance", "业绩通知",
        "system_announcement", "系统公告",
        "benefit", "权益通知",
        "exception", "异常任务");
    private static final Map<String, String> SCENE_DESCRIPTION_MAP = Map.of(
        "withdrawal", "用于业务员提交佣金提现申请后通知财务部门及时审核与付款，后台铃铛仅向财务部门和超级管理员展示",
        "order", "用于订单提报、支付、交付等关键节点的提醒，确保客户、业务员和管理层同步掌握订单状态",
        "lead", "用于客户选店后自动分配给业务员的线索提醒，帮助业务员及时跟进购车意向",
        "after_sale", "用于售后工单提交、处理、完结等节点提醒，统一售后进度反馈和服务触达",
        "insurance_renewal", "用于门店已交付车辆的保险到期续保提醒，按店长个人开关与提前天数触达",
        "commission", "用于结算单确认和付款完成后的佣金状态提醒，确保业务员可及时核对审核与到账进度",
        "performance", "用于业绩生成、达成播报、结算通知，保障全网业绩信息同步",
        "system_announcement", "用于总部公告、制度更新、活动通知等全局消息统一下发",
        "benefit", "用于权益授予、权益变更和权益到期提醒，统一权益口径和查看入口",
        "exception", "用于系统任务失败、通知投递失败和死信升级，仅生成后台超级管理员告警");
    private static final Map<String, String> SCENE_TIMING_CODE_MAP = Map.of(
        "withdrawal", "withdrawal_submitted",
        "order", "order_paid",
        "lead", "lead_assigned",
        "after_sale", "after_sale_created",
        "insurance_renewal", "insurance_expiring_daily",
        "commission", "commission_confirmed_or_paid",
        "performance", "performance_generated",
        "system_announcement", "manual_publish",
        "benefit", "benefit_granted",
        "exception", "system_task_failed");
    private static final Map<String, String> SCENE_TIMING_NAME_MAP = Map.of(
        "withdrawal", "业务员提交提现申请并成功冻结台账后立即触发",
        "order", "订单支付后立即触发",
        "lead", "线索分配给业务员后立即触发",
        "after_sale", "售后单提交后立即触发",
        "insurance_renewal", "每日扫描，进入店长设定的提前提醒窗口时触发",
        "commission", "佣金结算确认或付款登记后立即触发",
        "performance", "业绩生成后触发",
        "system_announcement", "公告发布时手动触发",
        "benefit", "权益授予后立即触发",
        "exception", "系统任务或通知投递达到失败阈值后立即触发");
    private static final Map<String, String> RECEIVER_SCOPE_MAP = Map.of(
        "withdrawal", "财务部门及超级管理员",
        "order", "下单客户、归属业务员、直属上级",
        "lead", "线索归属业务员",
        "after_sale", "提单客户、服务顾问、门店负责人",
        "insurance_renewal", "当前门店有效店长",
        "commission", "结算单受益业务员",
        "performance", "业绩归属人、直属上级、总部管理",
        "system_announcement", "按公告指定范围统一触达",
        "benefit", "权益获得人",
        "exception", "仅超级管理员");
    private static final Map<String, String> APP_TITLE_TEMPLATE_MAP = Map.of(
        "withdrawal", "新的佣金提现申请",
        "order", "订单进度通知",
        "lead", "线索提醒",
        "after_sale", "售后服务提醒",
        "insurance_renewal", "车辆续保提醒",
        "commission", "佣金结算通知",
        "performance", "业绩播报通知",
        "system_announcement", "总部公告通知",
        "benefit", "权益通知",
        "exception", "系统异常待处理");
    private static final Map<String, String> APP_CONTENT_TEMPLATE_MAP = Map.of(
        "withdrawal", "业务员 {applicantName} 提交了提现申请 {withdrawalNo}，金额 {amount} 元，请及时审核处理。",
        "order", "订单 {orderNo} {orderStatus}，客户 {customerName}，请及时查看订单详情。",
        "lead", "客户 {customerName} 对 {carModelName} 感兴趣，请及时跟进。",
        "after_sale", "售后单 {serviceNo} 当前状态：{caseStatus}，请及时联系客户 {customerName} 并安排服务。",
        "insurance_renewal", "客户 {customerName} 的车辆保险将于 {expireDate} 到期，距到期 {daysUntilExpiry} 天，请及时跟进续保。",
        "commission", "结算单 {settlementNo} {settlementStatus}，本次佣金金额 {amount} 元，请及时查看。",
        "performance", "您在 {period} 的业绩已生成，本期业绩金额 {amount} 元，请及时查收。",
        "system_announcement", "{noticeTitle} 已发布，请及时查看公告详情并按要求执行。",
        "benefit", "您的 {benefitName} 已生效，请及时查看权益详情。",
        "exception", "系统任务 {taskName} 执行失败：{failureReason}，请及时核查处理。");
    private static final Map<String, String> APP_REDIRECT_PATH_MAP = Map.of(
        "withdrawal", "/pages/salesman/mine/commission",
        "order", "/pages/salesman/order/index",
        "lead", "/pages/salesman/lead/index",
        "after_sale", "/pages/salesman/workorder/index",
        "insurance_renewal", "/pages/store/reminder/insurance",
        "commission", "/pages/salesman/mine/commission",
        "performance", "/pages/salesman/mine/overview",
        "system_announcement", "/pages/salesman/mine/notifications",
        "benefit", "/pages/salesman/mine/notifications",
        "exception", "/business-outbox");
    private static final Map<String, String> SMS_CONTENT_EXAMPLE_MAP = Map.of(
        "withdrawal", "【平台通知】业务员{applicantName}提交提现申请{withdrawalNo}，金额{amount}元，请及时审核处理。",
        "order", "【平台通知】订单{orderNo}已支付成功，请及时跟进客户{customerName}的交付流程。",
        "lead", "【平台通知】客户{customerName}对{carModelName}感兴趣，请及时跟进。",
        "after_sale", "【平台通知】售后单{serviceNo}已提交，请尽快安排处理并联系客户。",
        "insurance_renewal", "【平台通知】客户{customerName}的车辆保险将于{expireDate}到期，请及时跟进续保。",
        "commission", "【平台通知】结算单{settlementNo}{settlementStatus}，本次佣金{amount}元，请登录系统查看明细。",
        "performance", "【平台通知】您在{period}的业绩已生成，金额{amount}元，请及时查看。",
        "system_announcement", "【平台公告】{noticeTitle}已发布，请登录系统查看公告详情。",
        "benefit", "【平台通知】您的{benefitName}已生效，请登录系统查看详情。",
        "exception", "【系统告警】任务{taskName}执行失败，请管理员登录后台核查。");
    private static final Map<String, String> WECHAT_CONTENT_EXAMPLE_MAP = Map.of(
        "withdrawal", "关键词建议：提现申请单号、申请人、申请金额、提交时间",
        "order", "关键词建议：订单编号、客户姓名、支付状态、提醒时间",
        "lead", "关键词建议：客户姓名、意向车型、门店、分配时间",
        "after_sale", "关键词建议：售后单号、服务类型、处理进度、客服提示",
        "insurance_renewal", "关键词建议：客户姓名、订单编号、保险到期日、剩余天数",
        "commission", "关键词建议：结算单号、佣金金额、确认或付款状态、处理时间",
        "performance", "关键词建议：统计周期、业绩金额、达成率、生成时间",
        "system_announcement", "关键词建议：公告标题、公告摘要、发布部门、发布时间",
        "benefit", "关键词建议：权益名称、权益状态、生效时间、到期时间",
        "exception", "关键词建议：任务名称、失败原因、失败时间、业务事件编号");

    private final WeChatProperties weChatProperties;

    void validate(DistMessageNotifyConfigDTO dto) {
        if (dto == null) {
            throw new ServiceException("消息通知配置不能为空");
        }
        if (dto.getSceneConfigs() == null || dto.getSceneConfigs().size() != SCENE_ORDER.size()) {
            throw new ServiceException("通知场景配置必须完整覆盖订单、线索、售后、续保、佣金、提现、业绩、系统公告、权益、异常任务十类场景");
        }
        Map<String, DistMessageNotifySceneDTO> sceneMap = new LinkedHashMap<>();
        for (DistMessageNotifySceneDTO scene : dto.getSceneConfigs()) {
            if (scene == null || !SCENE_NAME_MAP.containsKey(scene.getSceneCode())) {
                throw new ServiceException("存在不支持的通知场景: "
                    + (scene == null ? null : scene.getSceneCode()));
            }
            if (sceneMap.put(scene.getSceneCode(), scene) != null) {
                throw new ServiceException("通知场景存在重复配置: " + scene.getSceneCode());
            }
        }
        for (String sceneCode : SCENE_ORDER) {
            if (!sceneMap.containsKey(sceneCode)) {
                throw new ServiceException("缺少通知场景配置: " + SCENE_NAME_MAP.get(sceneCode));
            }
        }
    }

    DistMessageNotifyConfigDTO defaultConfig(String noticeBarText) {
        DistMessageNotifyConfigDTO config = new DistMessageNotifyConfigDTO();
        config.setConfigEnabled(true);
        config.setAppPushEnabled(true);
        config.setSmsEnabled(true);
        config.setWechatEnabled(true);
        config.setSceneConfigs(buildDefaultScenes());
        config.setConfigDescription(CONFIG_DESCRIPTION);
        config.setNoticeBarText(noticeBarText);
        config.setAliyunConfigured(false);
        config.setAliyunTemplateScenes(new ArrayList<>());
        config.setWechatConfigured(false);
        config.setWechatTemplateScenes(new ArrayList<>());
        return config;
    }

    DistMessageNotifyConfigDTO mergeWithDefault(
        DistMessageNotifyConfig dbConfig,
        List<DistMessageNotifyScene> dbScenes,
        Map<String, DistMessageNotifyTemplate> smsTemplateMap,
        Map<String, DistMessageNotifyTemplate> wechatTemplateMap,
        String noticeBarText
    ) {
        DistMessageNotifyConfigDTO config = defaultConfig(noticeBarText);
        if (dbConfig == null) {
            return applyTemplateOverrides(config, smsTemplateMap, wechatTemplateMap);
        }
        config.setConfigEnabled(intToBool(dbConfig.getConfigEnabled(), true));
        config.setAppPushEnabled(intToBool(dbConfig.getAppPushEnabled(), true));
        config.setSmsEnabled(intToBool(dbConfig.getSmsEnabled(), true));
        config.setWechatEnabled(intToBool(dbConfig.getWechatEnabled(), true));

        Map<String, DistMessageNotifySceneDTO> parsedMap = new LinkedHashMap<>();
        if (dbScenes != null) {
            for (DistMessageNotifyScene item : dbScenes) {
                if (item != null && StringUtils.isNotEmpty(item.getSceneCode())) {
                    parsedMap.put(item.getSceneCode(), toSceneDTO(item));
                }
            }
        }
        List<DistMessageNotifySceneDTO> scenes = new ArrayList<>();
        for (String sceneCode : SCENE_ORDER) {
            boolean externalChannelEnabled = !"exception".equals(sceneCode);
            DistMessageNotifySceneDTO target = buildScene(sceneCode, externalChannelEnabled,
                externalChannelEnabled, externalChannelEnabled);
            mergeScene(target, parsedMap.get(sceneCode));
            scenes.add(target);
        }
        config.setSceneConfigs(scenes);
        return applyTemplateOverrides(config, smsTemplateMap, wechatTemplateMap);
    }

    DistMessageNotifyConfigDTO normalizePersistConfig(DistMessageNotifyConfigDTO dto) {
        DistMessageNotifyConfigDTO persist = new DistMessageNotifyConfigDTO();
        persist.setConfigEnabled(dto.getConfigEnabled());
        persist.setAppPushEnabled(dto.getAppPushEnabled());
        persist.setSmsEnabled(dto.getSmsEnabled());
        persist.setWechatEnabled(dto.getWechatEnabled());
        persist.setConfigDescription(CONFIG_DESCRIPTION);
        persist.setNoticeBarText(trimOrEmpty(dto.getNoticeBarText()));

        List<DistMessageNotifySceneDTO> scenes = new ArrayList<>();
        for (String sceneCode : SCENE_ORDER) {
            DistMessageNotifySceneDTO source = dto.getSceneConfigs().stream()
                .filter(item -> sceneCode.equals(item.getSceneCode()))
                .findFirst()
                .orElseThrow(() -> new ServiceException(
                    "缺少通知场景配置: " + SCENE_NAME_MAP.get(sceneCode)));
            DistMessageNotifySceneDTO target = buildScene(sceneCode,
                source.getAppPushEnabled(), source.getSmsEnabled(), source.getWechatEnabled());
            mergeScene(target, source);
            target.setSceneEnabled(source.getSceneEnabled());
            target.setSortOrder(source.getSortOrder());
            scenes.add(target);
        }
        persist.setSceneConfigs(scenes);
        return persist;
    }

    DistMessageNotifyScene toSceneEntity(Long configId, DistMessageNotifySceneDTO dto) {
        DistMessageNotifyScene scene = new DistMessageNotifyScene();
        scene.setConfigId(configId);
        scene.setSceneCode(dto.getSceneCode());
        scene.setSceneName(dto.getSceneName());
        scene.setBusinessTypeCode(dto.getBusinessTypeCode());
        scene.setBusinessTypeName(dto.getBusinessTypeName());
        scene.setSceneDescription(dto.getSceneDescription());
        scene.setTriggerTimingCode(dto.getTriggerTimingCode());
        scene.setTriggerTimingName(dto.getTriggerTimingName());
        scene.setReceiverScope(dto.getReceiverScope());
        scene.setSceneEnabled(boolToInt(dto.getSceneEnabled()));
        scene.setAppPushEnabled(boolToInt(dto.getAppPushEnabled()));
        scene.setAppPushTitleTemplate(dto.getAppPushTitleTemplate());
        scene.setAppPushContentTemplate(dto.getAppPushContentTemplate());
        scene.setAppPushRedirectPath(dto.getAppPushRedirectPath());
        scene.setSmsEnabled(boolToInt(dto.getSmsEnabled()));
        scene.setSmsSignName(dto.getSmsSignName());
        scene.setSmsTemplateCode(dto.getSmsTemplateCode());
        scene.setSmsContentExample(dto.getSmsContentExample());
        scene.setWechatEnabled(boolToInt(dto.getWechatEnabled()));
        scene.setWechatTemplateId(dto.getWechatTemplateId());
        scene.setWechatPagePath(dto.getWechatPagePath());
        scene.setWechatContentExample(dto.getWechatContentExample());
        scene.setSortOrder(dto.getSortOrder());
        scene.setRemark(dto.getRemark());
        return scene;
    }

    Integer boolToInt(Boolean value) {
        return Boolean.TRUE.equals(value) ? 1 : 0;
    }

    Boolean intToBool(Integer value, boolean defaultValue) {
        return value == null ? defaultValue : Integer.valueOf(1).equals(value);
    }

    private List<DistMessageNotifySceneDTO> buildDefaultScenes() {
        List<DistMessageNotifySceneDTO> scenes = new ArrayList<>();
        for (String sceneCode : SCENE_ORDER) {
            boolean externalChannelEnabled = !"exception".equals(sceneCode);
            scenes.add(buildScene(sceneCode, externalChannelEnabled,
                externalChannelEnabled, externalChannelEnabled));
        }
        return scenes;
    }

    private DistMessageNotifySceneDTO buildScene(String sceneCode, Boolean appPushEnabled,
                                                  Boolean smsEnabled, Boolean wechatEnabled) {
        DistMessageNotifySceneDTO scene = new DistMessageNotifySceneDTO();
        scene.setSceneCode(sceneCode);
        scene.setSceneName(SCENE_NAME_MAP.get(sceneCode));
        scene.setBusinessTypeCode(BUSINESS_TYPE_CODE_MAP.get(sceneCode));
        scene.setBusinessTypeName(SCENE_NAME_MAP.get(sceneCode));
        scene.setSceneDescription(SCENE_DESCRIPTION_MAP.get(sceneCode));
        scene.setTriggerTimingCode(SCENE_TIMING_CODE_MAP.get(sceneCode));
        scene.setTriggerTimingName(SCENE_TIMING_NAME_MAP.get(sceneCode));
        scene.setReceiverScope(RECEIVER_SCOPE_MAP.get(sceneCode));
        scene.setSceneEnabled(true);
        scene.setAppPushEnabled(appPushEnabled);
        scene.setAppPushTitleTemplate(APP_TITLE_TEMPLATE_MAP.get(sceneCode));
        scene.setAppPushContentTemplate(APP_CONTENT_TEMPLATE_MAP.get(sceneCode));
        scene.setAppPushRedirectPath(APP_REDIRECT_PATH_MAP.get(sceneCode));
        scene.setSmsEnabled(smsEnabled);
        scene.setSmsContentExample(SMS_CONTENT_EXAMPLE_MAP.get(sceneCode));
        scene.setWechatEnabled(wechatEnabled);
        scene.setWechatTemplateId(weChatProperties.getTemplateId(sceneCode));
        scene.setWechatPagePath(StringUtils.isNotEmpty(weChatProperties.getPagePath(sceneCode))
            ? weChatProperties.getPagePath(sceneCode) : APP_REDIRECT_PATH_MAP.get(sceneCode));
        scene.setWechatContentExample(WECHAT_CONTENT_EXAMPLE_MAP.get(sceneCode));
        scene.setSortOrder(SCENE_ORDER.indexOf(sceneCode) + 1);
        scene.setRemark("支持总部统一调整触达规则与文案模板");
        return scene;
    }

    private void mergeScene(DistMessageNotifySceneDTO target, DistMessageNotifySceneDTO source) {
        if (source == null) {
            return;
        }
        target.setSceneName(trimOrDefault(source.getSceneName(), target.getSceneName()));
        target.setBusinessTypeCode(trimOrDefault(source.getBusinessTypeCode(), target.getBusinessTypeCode()));
        target.setBusinessTypeName(trimOrDefault(source.getBusinessTypeName(), target.getBusinessTypeName()));
        target.setSceneDescription(trimOrDefault(source.getSceneDescription(), target.getSceneDescription()));
        target.setTriggerTimingCode(trimOrDefault(source.getTriggerTimingCode(), target.getTriggerTimingCode()));
        target.setTriggerTimingName(trimOrDefault(source.getTriggerTimingName(), target.getTriggerTimingName()));
        target.setReceiverScope(trimOrDefault(source.getReceiverScope(), target.getReceiverScope()));
        target.setSceneEnabled(defaultIfNull(source.getSceneEnabled(), target.getSceneEnabled()));
        target.setAppPushEnabled(defaultIfNull(source.getAppPushEnabled(), target.getAppPushEnabled()));
        target.setAppPushTitleTemplate(trimOrDefault(
            source.getAppPushTitleTemplate(), target.getAppPushTitleTemplate()));
        target.setAppPushContentTemplate(trimOrDefault(
            source.getAppPushContentTemplate(), target.getAppPushContentTemplate()));
        target.setAppPushRedirectPath(trimOrDefault(
            source.getAppPushRedirectPath(), target.getAppPushRedirectPath()));
        target.setSmsEnabled(defaultIfNull(source.getSmsEnabled(), target.getSmsEnabled()));
        target.setSmsSignName(trimOrDefault(source.getSmsSignName(), target.getSmsSignName()));
        target.setSmsTemplateCode(trimOrDefault(source.getSmsTemplateCode(), target.getSmsTemplateCode()));
        target.setSmsContentExample(trimOrDefault(source.getSmsContentExample(), target.getSmsContentExample()));
        target.setWechatEnabled(defaultIfNull(source.getWechatEnabled(), target.getWechatEnabled()));
        target.setWechatTemplateId(trimOrDefault(source.getWechatTemplateId(), target.getWechatTemplateId()));
        target.setWechatPagePath(trimOrDefault(source.getWechatPagePath(), target.getWechatPagePath()));
        target.setWechatContentExample(trimOrDefault(
            source.getWechatContentExample(), target.getWechatContentExample()));
        target.setSortOrder(source.getSortOrder() == null ? target.getSortOrder() : source.getSortOrder());
        target.setRemark(trimOrDefault(source.getRemark(), target.getRemark()));
    }

    private DistMessageNotifySceneDTO toSceneDTO(DistMessageNotifyScene scene) {
        DistMessageNotifySceneDTO dto = new DistMessageNotifySceneDTO();
        dto.setSceneCode(scene.getSceneCode());
        dto.setSceneName(scene.getSceneName());
        dto.setBusinessTypeCode(scene.getBusinessTypeCode());
        dto.setBusinessTypeName(scene.getBusinessTypeName());
        dto.setSceneDescription(scene.getSceneDescription());
        dto.setTriggerTimingCode(scene.getTriggerTimingCode());
        dto.setTriggerTimingName(scene.getTriggerTimingName());
        dto.setReceiverScope(scene.getReceiverScope());
        dto.setSceneEnabled(intToBool(scene.getSceneEnabled(), true));
        dto.setAppPushEnabled(intToBool(scene.getAppPushEnabled(), true));
        dto.setAppPushTitleTemplate(scene.getAppPushTitleTemplate());
        dto.setAppPushContentTemplate(scene.getAppPushContentTemplate());
        dto.setAppPushRedirectPath(scene.getAppPushRedirectPath());
        dto.setSmsEnabled(intToBool(scene.getSmsEnabled(), true));
        dto.setSmsSignName(scene.getSmsSignName());
        dto.setSmsTemplateCode(scene.getSmsTemplateCode());
        dto.setSmsContentExample(scene.getSmsContentExample());
        dto.setWechatEnabled(intToBool(scene.getWechatEnabled(), true));
        dto.setWechatTemplateId(scene.getWechatTemplateId());
        dto.setWechatPagePath(scene.getWechatPagePath());
        dto.setWechatContentExample(scene.getWechatContentExample());
        dto.setSortOrder(scene.getSortOrder());
        dto.setRemark(scene.getRemark());
        return dto;
    }

    private DistMessageNotifyConfigDTO applyTemplateOverrides(
        DistMessageNotifyConfigDTO config,
        Map<String, DistMessageNotifyTemplate> smsTemplateMap,
        Map<String, DistMessageNotifyTemplate> wechatTemplateMap
    ) {
        for (DistMessageNotifySceneDTO scene : config.getSceneConfigs()) {
            DistMessageNotifyTemplate sms = smsTemplateMap.get(scene.getSceneCode());
            if (sms != null) {
                scene.setSmsEnabled(intToBool(sms.getTemplateEnabled(), Boolean.TRUE.equals(scene.getSmsEnabled())));
                scene.setSmsSignName(trimNullable(sms.getSignName(), scene.getSmsSignName()));
                scene.setSmsTemplateCode(trimNullable(sms.getTemplateCode(), scene.getSmsTemplateCode()));
                scene.setSmsContentExample(trimNullable(
                    sms.getContentExample(), scene.getSmsContentExample()));
                scene.setSortOrder(sms.getSortOrder() == null ? scene.getSortOrder() : sms.getSortOrder());
            }
            DistMessageNotifyTemplate wechat = wechatTemplateMap.get(scene.getSceneCode());
            if (wechat != null) {
                scene.setWechatEnabled(intToBool(
                    wechat.getTemplateEnabled(), Boolean.TRUE.equals(scene.getWechatEnabled())));
                scene.setWechatTemplateId(trimNullable(
                    wechat.getTemplateCode(), scene.getWechatTemplateId()));
                scene.setWechatPagePath(trimNullable(
                    wechat.getPagePath(), scene.getWechatPagePath()));
                scene.setWechatContentExample(trimNullable(
                    wechat.getContentExample(), scene.getWechatContentExample()));
                scene.setSortOrder(wechat.getSortOrder() == null ? scene.getSortOrder() : wechat.getSortOrder());
            }
        }
        return config;
    }

    private String trimOrDefault(String value, String defaultValue) {
        return StringUtils.isNotEmpty(value) ? value.trim() : defaultValue;
    }

    /** 历史模板表允许用空串显式清空渠道字段，只有 null 才表示“不覆盖”。 */
    private String trimNullable(String value, String defaultValue) {
        return value == null ? defaultValue : value.trim();
    }

    private String trimOrEmpty(String value) {
        return StringUtils.isNotEmpty(value) ? value.trim() : StringUtils.EMPTY;
    }

    private Boolean defaultIfNull(Boolean value, Boolean defaultValue) {
        return value == null ? defaultValue : value;
    }
}
