package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.ruoyi.backend.entity.domain.DistMessageNotifyConfig;
import com.ruoyi.backend.entity.domain.DistMessageNotifyScene;
import com.ruoyi.backend.entity.domain.DistMessageNotifyTemplate;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.DistMessageNotifyConfigDTO;
import com.ruoyi.backend.entity.dto.DistMessageNotifySceneDTO;
import com.ruoyi.backend.entity.dto.DistMessageNotifyTestSmsDTO;
import com.ruoyi.backend.enums.DistUserLevel;
import com.ruoyi.backend.mapper.DistMessageNotifyConfigMapper;
import com.ruoyi.backend.mapper.DistMessageNotifySceneMapper;
import com.ruoyi.backend.mapper.DistMessageNotifyTemplateMapper;
import com.ruoyi.backend.service.DistAccessScopeService;
import com.ruoyi.backend.service.IDistMessageNotifyConfigService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.config.WeChatProperties;
import com.ruoyi.extend.model.AliyunSmsSendResult;
import com.ruoyi.extend.service.AliyunSmsService;
import com.ruoyi.system.domain.SysConfig;
import com.ruoyi.system.service.ISysConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DistMessageNotifyConfigServiceImpl implements IDistMessageNotifyConfigService {

    private static final String CONFIG_CODE = "global";
    private static final String CHANNEL_SMS = "sms";
    private static final String CHANNEL_WECHAT = "wechat";
    private static final String NOTICE_BAR_CONFIG_KEY = "app.auth.noticeBarText";
    private static final String NOTICE_BAR_CONFIG_NAME = "App公告栏文案";
    private static final String NOTICE_BAR_CONFIG_REMARK = "App 首页公告栏滚动展示文案";
    private static final String CONFIG_NAME = "消息与通知全局配置";
    private static final String CONFIG_REMARK = "统一配置APP推送、短信推送、微信消息通知场景与总开关";
    private static final String CONFIG_DESCRIPTION = "统一维护订单、售后、奖励、业绩、系统公告五类消息的触达规则、文案模板与推送时机";
    private static final List<String> SCENE_ORDER = List.of(
        "order",
        "after_sale",
        "reward",
        "performance",
        "system_announcement"
    );
    private static final Map<String, String> BUSINESS_TYPE_CODE_MAP = Map.of(
        "order", "trade_order",
        "after_sale", "service_after_sale",
        "reward", "benefit_reward",
        "performance", "performance_report",
        "system_announcement", "system_notice"
    );
    private static final Map<String, String> BUSINESS_TYPE_NAME_MAP = Map.of(
        "order", "订单通知",
        "after_sale", "售后通知",
        "reward", "奖励通知",
        "performance", "业绩通知",
        "system_announcement", "系统公告"
    );
    private static final Map<String, String> SCENE_NAME_MAP = Map.of(
        "order", "订单通知",
        "after_sale", "售后通知",
        "reward", "奖励通知",
        "performance", "业绩通知",
        "system_announcement", "系统公告"
    );
    private static final Map<String, String> SCENE_DESCRIPTION_MAP = Map.of(
        "order", "用于订单提报、支付、交付等关键节点的提醒，确保客户、业务员和管理层同步掌握订单状态",
        "after_sale", "用于售后工单提交、处理、完结等节点提醒，统一售后进度反馈和服务触达",
        "reward", "用于奖励发放、到账提醒、规则变更通知，统一奖励口径和到账预期",
        "performance", "用于业绩生成、达成播报、结算通知，保障全网业绩信息同步",
        "system_announcement", "用于总部公告、制度更新、活动通知等全局消息统一下发"
    );
    private static final Map<String, String> SCENE_TIMING_CODE_MAP = Map.of(
        "order", "order_paid",
        "after_sale", "after_sale_created",
        "reward", "reward_granted",
        "performance", "performance_generated",
        "system_announcement", "manual_publish"
    );
    private static final Map<String, String> SCENE_TIMING_NAME_MAP = Map.of(
        "order", "订单支付后立即触发",
        "after_sale", "售后单提交后立即触发",
        "reward", "奖励发放后立即触发",
        "performance", "业绩生成后触发",
        "system_announcement", "公告发布时手动触发"
    );
    private static final Map<String, String> RECEIVER_SCOPE_MAP = Map.of(
        "order", "下单客户、归属业务员、直属上级",
        "after_sale", "提单客户、服务顾问、门店负责人",
        "reward", "奖励获得人、直属上级、总部运营",
        "performance", "业绩归属人、直属上级、总部管理",
        "system_announcement", "按公告指定范围统一触达"
    );
    private static final Map<String, String> APP_TITLE_TEMPLATE_MAP = Map.of(
        "order", "订单进度通知",
        "after_sale", "售后服务提醒",
        "reward", "奖励到账提醒",
        "performance", "业绩播报通知",
        "system_announcement", "总部公告通知"
    );
    private static final Map<String, String> APP_CONTENT_TEMPLATE_MAP = Map.of(
        "order", "订单 {orderNo} 已完成支付，客户 {customerName} 请及时跟进后续交付流程。",
        "after_sale", "售后单 {serviceNo} 已创建，请及时联系客户 {customerName} 并安排服务。",
        "reward", "您有一笔 {rewardType} 奖励已生成，预计到账金额 {amount} 元，请及时查看。",
        "performance", "您在 {period} 的业绩已生成，本期业绩金额 {amount} 元，请及时查收。",
        "system_announcement", "{noticeTitle} 已发布，请及时查看公告详情并按要求执行。"
    );
    private static final Map<String, String> APP_REDIRECT_PATH_MAP = Map.of(
        "order", "/pages/order/detail/index",
        "after_sale", "/pages/afterSale/detail/index",
        "reward", "/pages/reward/index",
        "performance", "/pages/performance/index",
        "system_announcement", "/pages/notice/detail/index"
    );
    private static final Map<String, String> SMS_CONTENT_EXAMPLE_MAP = Map.of(
        "order", "【平台通知】订单{orderNo}已支付成功，请及时跟进客户{customerName}的交付流程。",
        "after_sale", "【平台通知】售后单{serviceNo}已提交，请尽快安排处理并联系客户。",
        "reward", "【平台通知】您的{rewardType}奖励已发放，金额{amount}元，请登录系统查看明细。",
        "performance", "【平台通知】您在{period}的业绩已生成，金额{amount}元，请及时查看。",
        "system_announcement", "【平台公告】{noticeTitle}已发布，请登录系统查看公告详情。"
    );
    private static final Map<String, String> WECHAT_CONTENT_EXAMPLE_MAP = Map.of(
        "order", "关键词建议：订单编号、客户姓名、支付状态、提醒时间",
        "after_sale", "关键词建议：售后单号、服务类型、处理进度、客服提示",
        "reward", "关键词建议：奖励名称、奖励金额、到账状态、到账时间",
        "performance", "关键词建议：统计周期、业绩金额、达成率、生成时间",
        "system_announcement", "关键词建议：公告标题、公告摘要、发布部门、发布时间"
    );

    private final DistMessageNotifyConfigMapper distMessageNotifyConfigMapper;
    private final DistMessageNotifySceneMapper distMessageNotifySceneMapper;
    private final DistMessageNotifyTemplateMapper distMessageNotifyTemplateMapper;
    private final AliyunSmsService aliyunSmsService;
    private final DistAccessScopeService distAccessScopeService;
    private final WeChatProperties weChatProperties;
    private final ISysConfigService sysConfigService;

    /**
     * 总部配置页面读取入口，负责装配已落库配置、默认配置以及当前模板可用性信息。
     */
    @Override
    public DistMessageNotifyConfigDTO getConfig() {
        assertHeadquartersOperator();
        return loadConfig();
    }

    @Override
    public DistMessageNotifyConfigDTO getRuntimeConfig() {
        return loadConfig();
    }

    /**
     * 把全局主配置、场景配置和渠道模板配置视作一份虚拟文档，按“默认值 + 数据库覆盖”方式统一组装。
     */
    private DistMessageNotifyConfigDTO loadConfig() {
        DistMessageNotifyConfigDTO config = defaultConfig();
        DistMessageNotifyConfig dbConfig = distMessageNotifyConfigMapper.selectOne(Wrappers.<DistMessageNotifyConfig>lambdaQuery()
            .eq(DistMessageNotifyConfig::getConfigCode, CONFIG_CODE)
            .last("limit 1"));
        Map<String, DistMessageNotifyTemplate> smsTemplateMap = loadTemplateMap(CHANNEL_SMS);
        Map<String, DistMessageNotifyTemplate> wechatTemplateMap = loadTemplateMap(CHANNEL_WECHAT);
        // 先尽量以数据库配置覆盖默认值；如果只剩渠道模板，也要把模板信息补回运行态配置里。
        if (dbConfig != null) {
            List<DistMessageNotifyScene> dbScenes = distMessageNotifySceneMapper.selectList(Wrappers.<DistMessageNotifyScene>lambdaQuery()
                .eq(DistMessageNotifyScene::getConfigId, dbConfig.getId())
                .orderByAsc(DistMessageNotifyScene::getSortOrder, DistMessageNotifyScene::getId));
            config = mergeWithDefault(dbConfig, dbScenes, smsTemplateMap, wechatTemplateMap);
        } else if (!smsTemplateMap.isEmpty() || !wechatTemplateMap.isEmpty()) {
            config = mergeWithDefault(null, new ArrayList<>(), smsTemplateMap, wechatTemplateMap);
        }
        // 运行态还要额外告诉前端当前短信/公众号通道是否真正可用，避免只看到配置值却不知道外部能力状态。
        config.setAliyunConfigured(aliyunSmsService.isConfigured());
        config.setAliyunTemplateScenes(buildAliyunTemplateScenes());
        config.setWechatConfigured(StringUtils.isNotEmpty(weChatProperties.getAppId())
            && StringUtils.isNotEmpty(weChatProperties.getAppSecret())
            && !buildWechatTemplateScenes().isEmpty());
        config.setWechatTemplateScenes(buildWechatTemplateScenes());
        return config;
    }

    /**
     * 保存消息通知配置：先落全局主配置，再按规范化后的场景配置重建场景表，并同步渠道模板表。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveConfig(DistMessageNotifyConfigDTO dto) {
        assertHeadquartersOperator();
        validateConfig(dto);
        DistMessageNotifyConfigDTO persistConfig = normalizePersistConfig(dto);

        DistMessageNotifyConfig dbConfig = distMessageNotifyConfigMapper.selectOne(Wrappers.<DistMessageNotifyConfig>lambdaQuery()
            .eq(DistMessageNotifyConfig::getConfigCode, CONFIG_CODE)
            .last("limit 1"));
        // 全局配置在库里只维护一条记录，保存时根据是否已存在决定插入还是更新。
        boolean insert = dbConfig == null;
        if (insert) {
            dbConfig = new DistMessageNotifyConfig();
            dbConfig.setConfigCode(CONFIG_CODE);
            dbConfig.setCreateBy(SecurityUtils.getUsername());
        } else {
            dbConfig.setUpdateBy(SecurityUtils.getUsername());
        }
        dbConfig.setConfigName(CONFIG_NAME);
        dbConfig.setConfigEnabled(boolToInt(persistConfig.getConfigEnabled()));
        dbConfig.setAppPushEnabled(boolToInt(persistConfig.getAppPushEnabled()));
        dbConfig.setSmsEnabled(boolToInt(persistConfig.getSmsEnabled()));
        dbConfig.setWechatEnabled(boolToInt(persistConfig.getWechatEnabled()));
        dbConfig.setRemark(CONFIG_REMARK);
        if (insert) {
            distMessageNotifyConfigMapper.insert(dbConfig);
        } else {
            distMessageNotifyConfigMapper.updateById(dbConfig);
        }

        // 场景配置直接整表重建，避免历史字段残留导致不同场景版本混用。
        distMessageNotifySceneMapper.delete(Wrappers.<DistMessageNotifyScene>lambdaQuery()
            .eq(DistMessageNotifyScene::getConfigId, dbConfig.getId()));
        for (DistMessageNotifySceneDTO sceneDTO : persistConfig.getSceneConfigs()) {
            DistMessageNotifyScene scene = toSceneEntity(dbConfig.getId(), sceneDTO);
            scene.setCreateBy(SecurityUtils.getUsername());
            scene.setUpdateBy(SecurityUtils.getUsername());
            distMessageNotifySceneMapper.insert(scene);
        }
        syncTemplateTables(persistConfig);
        syncNoticeBarConfig(persistConfig.getNoticeBarText());
    }

    /**
     * 发送一次性测试短信，优先复用场景模板，也支持显式传入模板编码做临时验证。
     */
    @Override
    public AliyunSmsSendResult sendTestSms(DistMessageNotifyTestSmsDTO dto) {
        assertHeadquartersOperator();
        if (dto == null) {
            throw new ServiceException("测试短信参数不能为空");
        }
        DistMessageNotifyConfigDTO config = getRuntimeConfig();
        if (!Boolean.TRUE.equals(config.getSmsEnabled())) {
            throw new ServiceException("当前全局短信推送总开关未开启");
        }
        if (StringUtils.isNotEmpty(dto.getSceneCode())) {
            DistMessageNotifySceneDTO scene = assertSceneSmsEnabled(config, dto.getSceneCode());
            String templateCode = StringUtils.isNotEmpty(dto.getTemplateCode()) ? dto.getTemplateCode() : scene.getSmsTemplateCode();
            if (StringUtils.isEmpty(templateCode)) {
                throw new ServiceException(scene.getSceneName() + "尚未配置短信模板编码");
            }
            return aliyunSmsService.sendSms(dto.getPhoneNumber(), templateCode, dto.getTemplateParams(), dto.getOutId());
        }
        if (StringUtils.isEmpty(dto.getTemplateCode())) {
            throw new ServiceException("测试短信未指定场景时，必须传入模板编码");
        }
        return aliyunSmsService.sendSms(dto.getPhoneNumber(), dto.getTemplateCode(), dto.getTemplateParams(), dto.getOutId());
    }

    /**
     * 运行时短信发送入口：优先使用当前场景配置中的模板编码，未配置时再回退到阿里云按场景查模板。
     */
    @Override
    public AliyunSmsSendResult sendSceneSms(String sceneCode, String phoneNumber, Map<String, String> templateParams, String outId) {
        DistMessageNotifyConfigDTO config = getRuntimeConfig();
        if (!Boolean.TRUE.equals(config.getSmsEnabled())) {
            throw new ServiceException("当前全局短信推送总开关未开启");
        }
        DistMessageNotifySceneDTO scene = assertSceneSmsEnabled(config, sceneCode);
        String templateCode = scene.getSmsTemplateCode();
        if (StringUtils.isNotEmpty(templateCode)) {
            return aliyunSmsService.sendSms(phoneNumber, templateCode, templateParams, outId);
        }
        return aliyunSmsService.sendSceneSms(sceneCode, phoneNumber, templateParams, outId);
    }

    /**
     * 校验前端提交的场景配置必须完整覆盖固定场景集合，且不能缺失或重复。
     */
    private void validateConfig(DistMessageNotifyConfigDTO dto) {
        if (dto == null) {
            throw new ServiceException("消息通知配置不能为空");
        }
        if (dto.getSceneConfigs() == null || dto.getSceneConfigs().size() != SCENE_ORDER.size()) {
            throw new ServiceException("通知场景配置必须完整覆盖订单、售后、奖励、业绩、系统公告五类场景");
        }
        Map<String, DistMessageNotifySceneDTO> sceneMap = new LinkedHashMap<>();
        for (DistMessageNotifySceneDTO scene : dto.getSceneConfigs()) {
            if (!SCENE_NAME_MAP.containsKey(scene.getSceneCode())) {
                throw new ServiceException("存在不支持的通知场景: " + scene.getSceneCode());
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

    /**
     * 构造一份完整默认配置骨架，后续合并逻辑可以直接假定所有场景和渠道字段都已存在。
     */
    private DistMessageNotifyConfigDTO defaultConfig() {
        DistMessageNotifyConfigDTO config = new DistMessageNotifyConfigDTO();
        config.setConfigEnabled(true);
        config.setAppPushEnabled(true);
        config.setSmsEnabled(true);
        config.setWechatEnabled(true);
        config.setSceneConfigs(buildDefaultScenes());
        config.setConfigDescription(CONFIG_DESCRIPTION);
        config.setNoticeBarText(loadNoticeBarText());
        config.setAliyunConfigured(false);
        config.setAliyunTemplateScenes(new ArrayList<>());
        config.setWechatConfigured(false);
        config.setWechatTemplateScenes(new ArrayList<>());
        return config;
    }

    /**
     * 将数据库配置覆盖到默认骨架上，保证老数据缺少新字段时仍能拿到合理默认值。
     */
    private DistMessageNotifyConfigDTO mergeWithDefault(
        DistMessageNotifyConfig dbConfig,
        List<DistMessageNotifyScene> dbScenes,
        Map<String, DistMessageNotifyTemplate> smsTemplateMap,
        Map<String, DistMessageNotifyTemplate> wechatTemplateMap
    ) {
        DistMessageNotifyConfigDTO config = defaultConfig();
        if (dbConfig == null) {
            return applyTemplateOverrides(config, smsTemplateMap, wechatTemplateMap);
        }
        config.setConfigEnabled(intToBool(dbConfig.getConfigEnabled(), true));
        config.setAppPushEnabled(intToBool(dbConfig.getAppPushEnabled(), true));
        config.setSmsEnabled(intToBool(dbConfig.getSmsEnabled(), true));
        config.setWechatEnabled(intToBool(dbConfig.getWechatEnabled(), true));
        Map<String, DistMessageNotifySceneDTO> parsedMap = new LinkedHashMap<>();
        // 先把数据库场景转成按 sceneCode 索引的映射，后面按固定顺序回填，保证页面顺序稳定。
        if (dbScenes != null) {
            for (DistMessageNotifyScene item : dbScenes) {
                if (item != null && StringUtils.isNotEmpty(item.getSceneCode())) {
                    parsedMap.put(item.getSceneCode(), toSceneDTO(item));
                }
            }
        }
        List<DistMessageNotifySceneDTO> scenes = new ArrayList<>();
        for (String sceneCode : SCENE_ORDER) {
            DistMessageNotifySceneDTO defaultScene = buildScene(sceneCode, true, true, true);
            DistMessageNotifySceneDTO parsedScene = parsedMap.get(sceneCode);
            if (parsedScene != null) {
                // 默认值先兜底，数据库里真正有值的字段再逐项覆盖，避免旧数据把新字段“覆盖成空”。
                if (StringUtils.isNotEmpty(parsedScene.getSceneName())) {
                    defaultScene.setSceneName(parsedScene.getSceneName().trim());
                }
                if (StringUtils.isNotEmpty(parsedScene.getBusinessTypeCode())) {
                    defaultScene.setBusinessTypeCode(parsedScene.getBusinessTypeCode().trim());
                }
                if (StringUtils.isNotEmpty(parsedScene.getBusinessTypeName())) {
                    defaultScene.setBusinessTypeName(parsedScene.getBusinessTypeName().trim());
                }
                if (StringUtils.isNotEmpty(parsedScene.getSceneDescription())) {
                    defaultScene.setSceneDescription(parsedScene.getSceneDescription().trim());
                }
                if (StringUtils.isNotEmpty(parsedScene.getTriggerTimingCode())) {
                    defaultScene.setTriggerTimingCode(parsedScene.getTriggerTimingCode().trim());
                }
                if (StringUtils.isNotEmpty(parsedScene.getTriggerTimingName())) {
                    defaultScene.setTriggerTimingName(parsedScene.getTriggerTimingName().trim());
                }
                if (StringUtils.isNotEmpty(parsedScene.getReceiverScope())) {
                    defaultScene.setReceiverScope(parsedScene.getReceiverScope().trim());
                }
                if (parsedScene.getSceneEnabled() != null) {
                    defaultScene.setSceneEnabled(parsedScene.getSceneEnabled());
                }
                if (parsedScene.getAppPushEnabled() != null) {
                    defaultScene.setAppPushEnabled(parsedScene.getAppPushEnabled());
                }
                if (StringUtils.isNotEmpty(parsedScene.getAppPushTitleTemplate())) {
                    defaultScene.setAppPushTitleTemplate(parsedScene.getAppPushTitleTemplate().trim());
                }
                if (StringUtils.isNotEmpty(parsedScene.getAppPushContentTemplate())) {
                    defaultScene.setAppPushContentTemplate(parsedScene.getAppPushContentTemplate().trim());
                }
                if (StringUtils.isNotEmpty(parsedScene.getAppPushRedirectPath())) {
                    defaultScene.setAppPushRedirectPath(parsedScene.getAppPushRedirectPath().trim());
                }
                if (parsedScene.getSmsEnabled() != null) {
                    defaultScene.setSmsEnabled(parsedScene.getSmsEnabled());
                }
                if (StringUtils.isNotEmpty(parsedScene.getSmsSignName())) {
                    defaultScene.setSmsSignName(parsedScene.getSmsSignName().trim());
                }
                if (StringUtils.isNotEmpty(parsedScene.getSmsTemplateCode())) {
                    defaultScene.setSmsTemplateCode(parsedScene.getSmsTemplateCode().trim());
                }
                if (StringUtils.isNotEmpty(parsedScene.getSmsContentExample())) {
                    defaultScene.setSmsContentExample(parsedScene.getSmsContentExample().trim());
                }
                if (parsedScene.getWechatEnabled() != null) {
                    defaultScene.setWechatEnabled(parsedScene.getWechatEnabled());
                }
                if (StringUtils.isNotEmpty(parsedScene.getWechatTemplateId())) {
                    defaultScene.setWechatTemplateId(parsedScene.getWechatTemplateId().trim());
                }
                if (StringUtils.isNotEmpty(parsedScene.getWechatPagePath())) {
                    defaultScene.setWechatPagePath(parsedScene.getWechatPagePath().trim());
                }
                if (StringUtils.isNotEmpty(parsedScene.getWechatContentExample())) {
                    defaultScene.setWechatContentExample(parsedScene.getWechatContentExample().trim());
                }
                if (parsedScene.getSortOrder() != null) {
                    defaultScene.setSortOrder(parsedScene.getSortOrder());
                }
                if (StringUtils.isNotEmpty(parsedScene.getRemark())) {
                    defaultScene.setRemark(parsedScene.getRemark().trim());
                }
            }
            scenes.add(defaultScene);
        }
        config.setSceneConfigs(scenes);
        return applyTemplateOverrides(config, smsTemplateMap, wechatTemplateMap);
    }

    /**
     * 生成最终落库用 DTO：统一场景顺序、清洗文本内容，保证后续同步表结构时结果可预测。
     */
    private DistMessageNotifyConfigDTO normalizePersistConfig(DistMessageNotifyConfigDTO dto) {
        DistMessageNotifyConfigDTO persist = new DistMessageNotifyConfigDTO();
        persist.setConfigEnabled(dto.getConfigEnabled());
        persist.setAppPushEnabled(dto.getAppPushEnabled());
        persist.setSmsEnabled(dto.getSmsEnabled());
        persist.setWechatEnabled(dto.getWechatEnabled());
        // "全局配置说明" 作为固定说明文案展示，不参与持久化修改。
        persist.setConfigDescription(CONFIG_DESCRIPTION);
        persist.setNoticeBarText(StringUtils.isNotEmpty(dto.getNoticeBarText())
            ? dto.getNoticeBarText().trim()
            : StringUtils.EMPTY);
        List<DistMessageNotifySceneDTO> scenes = new ArrayList<>();
        // 保存时强制按系统定义顺序重排场景，避免前端传参顺序影响库表内容。
        for (String sceneCode : SCENE_ORDER) {
            DistMessageNotifySceneDTO source = dto.getSceneConfigs().stream()
                .filter(item -> sceneCode.equals(item.getSceneCode()))
                .findFirst()
                .orElseThrow(() -> new ServiceException("缺少通知场景配置: " + SCENE_NAME_MAP.get(sceneCode)));
            DistMessageNotifySceneDTO scene = buildScene(sceneCode, source.getAppPushEnabled(), source.getSmsEnabled(), source.getWechatEnabled());
            scene.setSceneName(StringUtils.isNotEmpty(source.getSceneName()) ? source.getSceneName().trim() : scene.getSceneName());
            scene.setBusinessTypeCode(StringUtils.isNotEmpty(source.getBusinessTypeCode()) ? source.getBusinessTypeCode().trim() : scene.getBusinessTypeCode());
            scene.setBusinessTypeName(StringUtils.isNotEmpty(source.getBusinessTypeName()) ? source.getBusinessTypeName().trim() : scene.getBusinessTypeName());
            scene.setSceneEnabled(source.getSceneEnabled());
            if (StringUtils.isNotEmpty(source.getTriggerTimingCode())) {
                scene.setTriggerTimingCode(source.getTriggerTimingCode().trim());
            }
            if (StringUtils.isNotEmpty(source.getTriggerTimingName())) {
                scene.setTriggerTimingName(source.getTriggerTimingName().trim());
            }
            if (StringUtils.isNotEmpty(source.getSceneDescription())) {
                scene.setSceneDescription(source.getSceneDescription().trim());
            }
            if (StringUtils.isNotEmpty(source.getReceiverScope())) {
                scene.setReceiverScope(source.getReceiverScope().trim());
            }
            if (StringUtils.isNotEmpty(source.getAppPushTitleTemplate())) {
                scene.setAppPushTitleTemplate(source.getAppPushTitleTemplate().trim());
            }
            if (StringUtils.isNotEmpty(source.getAppPushContentTemplate())) {
                scene.setAppPushContentTemplate(source.getAppPushContentTemplate().trim());
            }
            if (StringUtils.isNotEmpty(source.getAppPushRedirectPath())) {
                scene.setAppPushRedirectPath(source.getAppPushRedirectPath().trim());
            }
            if (StringUtils.isNotEmpty(source.getSmsSignName())) {
                scene.setSmsSignName(source.getSmsSignName().trim());
            }
            if (StringUtils.isNotEmpty(source.getSmsTemplateCode())) {
                scene.setSmsTemplateCode(source.getSmsTemplateCode().trim());
            }
            if (StringUtils.isNotEmpty(source.getSmsContentExample())) {
                scene.setSmsContentExample(source.getSmsContentExample().trim());
            }
            if (StringUtils.isNotEmpty(source.getWechatTemplateId())) {
                scene.setWechatTemplateId(source.getWechatTemplateId().trim());
            }
            if (StringUtils.isNotEmpty(source.getWechatPagePath())) {
                scene.setWechatPagePath(source.getWechatPagePath().trim());
            }
            if (StringUtils.isNotEmpty(source.getWechatContentExample())) {
                scene.setWechatContentExample(source.getWechatContentExample().trim());
            }
            scene.setSortOrder(source.getSortOrder());
            if (StringUtils.isNotEmpty(source.getRemark())) {
                scene.setRemark(source.getRemark().trim());
            }
            scenes.add(scene);
        }
        persist.setSceneConfigs(scenes);
        return persist;
    }

    private List<DistMessageNotifySceneDTO> buildDefaultScenes() {
        List<DistMessageNotifySceneDTO> scenes = new ArrayList<>();
        for (String sceneCode : SCENE_ORDER) {
            scenes.add(buildScene(sceneCode, true, true, true));
        }
        return scenes;
    }

    /**
     * 基于代码默认值和当前微信配置构造完整场景 DTO，让每个渠道都从统一基线开始。
     */
    private DistMessageNotifySceneDTO buildScene(String sceneCode, Boolean appPushEnabled, Boolean smsEnabled, Boolean wechatEnabled) {
        DistMessageNotifySceneDTO scene = new DistMessageNotifySceneDTO();
        scene.setSceneCode(sceneCode);
        scene.setSceneName(SCENE_NAME_MAP.get(sceneCode));
        scene.setBusinessTypeCode(BUSINESS_TYPE_CODE_MAP.get(sceneCode));
        scene.setBusinessTypeName(BUSINESS_TYPE_NAME_MAP.get(sceneCode));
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
        scene.setSmsSignName(null);
        scene.setSmsTemplateCode(null);
        scene.setSmsContentExample(SMS_CONTENT_EXAMPLE_MAP.get(sceneCode));
        scene.setWechatEnabled(wechatEnabled);
        scene.setWechatTemplateId(weChatProperties.getTemplateId(sceneCode));
        scene.setWechatPagePath(StringUtils.isNotEmpty(weChatProperties.getPagePath(sceneCode))
            ? weChatProperties.getPagePath(sceneCode)
            : APP_REDIRECT_PATH_MAP.get(sceneCode));
        scene.setWechatContentExample(WECHAT_CONTENT_EXAMPLE_MAP.get(sceneCode));
        scene.setSortOrder(SCENE_ORDER.indexOf(sceneCode) + 1);
        scene.setRemark("支持总部统一调整触达规则与文案模板");
        return scene;
    }

    private DistMessageNotifyScene toSceneEntity(Long configId, DistMessageNotifySceneDTO dto) {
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

    /**
     * 按渠道加载每个场景对应的一条模板记录，并保持配置页依赖的稳定排序。
     */
    private Map<String, DistMessageNotifyTemplate> loadTemplateMap(String channelType) {
        return distMessageNotifyTemplateMapper.selectList(Wrappers.<DistMessageNotifyTemplate>lambdaQuery()
                .eq(DistMessageNotifyTemplate::getChannelType, channelType)
                .orderByAsc(DistMessageNotifyTemplate::getSortOrder, DistMessageNotifyTemplate::getId))
            .stream()
            .filter(item -> item != null && StringUtils.isNotEmpty(item.getSceneCode()))
            .collect(Collectors.toMap(
                DistMessageNotifyTemplate::getSceneCode,
                Function.identity(),
                (left, right) -> left,
                LinkedHashMap::new
            ));
    }

    /**
     * 让历史模板表继续覆盖场景里的渠道字段，兼容旧版数据结构下的运行态读取。
     */
    private String loadNoticeBarText() {
        String noticeBarText = sysConfigService.selectConfigByKey(NOTICE_BAR_CONFIG_KEY);
        return StringUtils.isNotEmpty(noticeBarText) ? noticeBarText.trim() : StringUtils.EMPTY;
    }

    private void syncNoticeBarConfig(String noticeBarText) {
        String normalizedText = StringUtils.isNotEmpty(noticeBarText) ? noticeBarText.trim() : StringUtils.EMPTY;
        SysConfig query = new SysConfig();
        query.setConfigKey(NOTICE_BAR_CONFIG_KEY);
        List<SysConfig> configList = sysConfigService.selectConfigList(query);
        String username = SecurityUtils.getUsername();
        if (configList == null || configList.isEmpty()) {
            SysConfig config = new SysConfig();
            config.setConfigName(NOTICE_BAR_CONFIG_NAME);
            config.setConfigKey(NOTICE_BAR_CONFIG_KEY);
            config.setConfigValue(normalizedText);
            config.setConfigType("N");
            config.setRemark(NOTICE_BAR_CONFIG_REMARK);
            config.setCreateBy(username);
            sysConfigService.insertConfig(config);
            return;
        }
        SysConfig config = configList.get(0);
        config.setConfigName(NOTICE_BAR_CONFIG_NAME);
        config.setConfigKey(NOTICE_BAR_CONFIG_KEY);
        config.setConfigValue(normalizedText);
        config.setConfigType("N");
        config.setRemark(NOTICE_BAR_CONFIG_REMARK);
        config.setUpdateBy(username);
        sysConfigService.updateConfig(config);
    }

    private DistMessageNotifyConfigDTO applyTemplateOverrides(
        DistMessageNotifyConfigDTO config,
        Map<String, DistMessageNotifyTemplate> smsTemplateMap,
        Map<String, DistMessageNotifyTemplate> wechatTemplateMap
    ) {
        if (config.getSceneConfigs() == null) {
            return config;
        }
        for (DistMessageNotifySceneDTO scene : config.getSceneConfigs()) {
            if (scene == null || StringUtils.isEmpty(scene.getSceneCode())) {
                continue;
            }
            // 短信模板表仍然是短信字段的权威来源，命中时直接覆盖场景中的同名字段。
            DistMessageNotifyTemplate smsTemplate = smsTemplateMap.get(scene.getSceneCode());
            if (smsTemplate != null) {
                scene.setSmsEnabled(intToBool(smsTemplate.getTemplateEnabled(), Boolean.TRUE.equals(scene.getSmsEnabled())));
                if (smsTemplate.getSignName() != null) {
                    scene.setSmsSignName(smsTemplate.getSignName().trim());
                }
                if (smsTemplate.getTemplateCode() != null) {
                    scene.setSmsTemplateCode(smsTemplate.getTemplateCode().trim());
                }
                if (smsTemplate.getContentExample() != null) {
                    scene.setSmsContentExample(smsTemplate.getContentExample().trim());
                }
                if (smsTemplate.getSortOrder() != null) {
                    scene.setSortOrder(smsTemplate.getSortOrder());
                }
            }
            // 微信模板表独立维护模板 ID、跳转页和文案示例，同样按旧表内容回填。
            DistMessageNotifyTemplate wechatTemplate = wechatTemplateMap.get(scene.getSceneCode());
            if (wechatTemplate != null) {
                scene.setWechatEnabled(intToBool(wechatTemplate.getTemplateEnabled(), Boolean.TRUE.equals(scene.getWechatEnabled())));
                if (wechatTemplate.getTemplateCode() != null) {
                    scene.setWechatTemplateId(wechatTemplate.getTemplateCode().trim());
                }
                if (wechatTemplate.getPagePath() != null) {
                    scene.setWechatPagePath(wechatTemplate.getPagePath().trim());
                }
                if (wechatTemplate.getContentExample() != null) {
                    scene.setWechatContentExample(wechatTemplate.getContentExample().trim());
                }
                if (wechatTemplate.getSortOrder() != null) {
                    scene.setSortOrder(wechatTemplate.getSortOrder());
                }
            }
        }
        return config;
    }

    /**
     * 按规范化后的场景配置重建模板表，确保短信和微信模板始终是场景配置的稳定投影。
     */
    private void syncTemplateTables(DistMessageNotifyConfigDTO persistConfig) {
        List<String> sceneCodes = persistConfig.getSceneConfigs().stream()
            .map(DistMessageNotifySceneDTO::getSceneCode)
            .filter(StringUtils::isNotEmpty)
            .collect(Collectors.toList());
        if (sceneCodes.isEmpty()) {
            return;
        }

        // 先删后插，确保场景模板与当前保存内容完全一致，不保留历史孤儿记录。
        distMessageNotifyTemplateMapper.delete(Wrappers.<DistMessageNotifyTemplate>lambdaQuery()
            .in(DistMessageNotifyTemplate::getSceneCode, sceneCodes));

        String username = SecurityUtils.getUsername();
        for (DistMessageNotifySceneDTO sceneDTO : persistConfig.getSceneConfigs()) {
            // 每个场景固定生成两条模板记录：一条短信，一条微信公众号模板。
            DistMessageNotifyTemplate smsTemplate = toTemplateEntity(sceneDTO, CHANNEL_SMS);
            smsTemplate.setCreateBy(username);
            smsTemplate.setUpdateBy(username);
            distMessageNotifyTemplateMapper.insert(smsTemplate);

            DistMessageNotifyTemplate wechatTemplate = toTemplateEntity(sceneDTO, CHANNEL_WECHAT);
            wechatTemplate.setCreateBy(username);
            wechatTemplate.setUpdateBy(username);
            distMessageNotifyTemplateMapper.insert(wechatTemplate);
        }
    }

    private DistMessageNotifyTemplate toTemplateEntity(DistMessageNotifySceneDTO dto, String channelType) {
        DistMessageNotifyTemplate template = new DistMessageNotifyTemplate();
        template.setSceneCode(dto.getSceneCode());
        template.setSceneName(dto.getSceneName());
        template.setBusinessTypeCode(dto.getBusinessTypeCode());
        template.setBusinessTypeName(dto.getBusinessTypeName());
        template.setChannelType(channelType);
        template.setSortOrder(dto.getSortOrder());
        template.setRemark(dto.getRemark());
        if (CHANNEL_SMS.equals(channelType)) {
            template.setTemplateEnabled(boolToInt(dto.getSmsEnabled()));
            template.setSignName(dto.getSmsSignName());
            template.setTemplateCode(dto.getSmsTemplateCode());
            template.setPagePath(null);
            template.setContentExample(dto.getSmsContentExample());
        } else {
            template.setTemplateEnabled(boolToInt(dto.getWechatEnabled()));
            template.setSignName(null);
            template.setTemplateCode(dto.getWechatTemplateId());
            template.setPagePath(dto.getWechatPagePath());
            template.setContentExample(dto.getWechatContentExample());
        }
        return template;
    }

    /**
     * 统一校验全局开关、场景开关和短信渠道开关，只有全部打开才允许发短信。
     */
    private DistMessageNotifySceneDTO assertSceneSmsEnabled(DistMessageNotifyConfigDTO config, String sceneCode) {
        DistMessageNotifySceneDTO scene = config.getSceneConfigs().stream()
            .filter(item -> sceneCode.equals(item.getSceneCode()))
            .findFirst()
            .orElseThrow(() -> new ServiceException("未找到通知场景配置: " + sceneCode));
        if (!Boolean.TRUE.equals(config.getConfigEnabled())) {
            throw new ServiceException("当前消息通知配置总开关未开启");
        }
        if (!Boolean.TRUE.equals(scene.getSceneEnabled())) {
            throw new ServiceException(scene.getSceneName() + "场景总开关未开启");
        }
        if (!Boolean.TRUE.equals(scene.getSmsEnabled())) {
            throw new ServiceException(scene.getSceneName() + "的短信推送开关未开启");
        }
        return scene;
    }

    private ArrayList<String> buildAliyunTemplateScenes() {
        Set<String> scenes = new LinkedHashSet<>();
        distMessageNotifyTemplateMapper.selectList(Wrappers.<DistMessageNotifyTemplate>lambdaQuery()
                .eq(DistMessageNotifyTemplate::getChannelType, CHANNEL_SMS)
                .eq(DistMessageNotifyTemplate::getTemplateEnabled, 1)
                .orderByAsc(DistMessageNotifyTemplate::getSortOrder, DistMessageNotifyTemplate::getId))
            .stream()
            .map(DistMessageNotifyTemplate::getSceneCode)
            .filter(StringUtils::isNotEmpty)
            .forEach(scenes::add);
        return new ArrayList<>(scenes);
    }

    private ArrayList<String> buildWechatTemplateScenes() {
        Set<String> scenes = new LinkedHashSet<>();
        distMessageNotifyTemplateMapper.selectList(Wrappers.<DistMessageNotifyTemplate>lambdaQuery()
                .eq(DistMessageNotifyTemplate::getChannelType, CHANNEL_WECHAT)
                .eq(DistMessageNotifyTemplate::getTemplateEnabled, 1)
                .orderByAsc(DistMessageNotifyTemplate::getSortOrder, DistMessageNotifyTemplate::getId))
            .stream()
            .map(DistMessageNotifyTemplate::getSceneCode)
            .filter(StringUtils::isNotEmpty)
            .forEach(scenes::add);
        return new ArrayList<>(scenes);
    }

    private Integer boolToInt(Boolean value) {
        return Boolean.TRUE.equals(value) ? 1 : 0;
    }

    private Boolean intToBool(Integer value, boolean defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        return Integer.valueOf(1).equals(value);
    }

    /**
     * 这套配置对全量场景和所有发送渠道生效，因此只允许总部账号维护。
     */
    private void assertHeadquartersOperator() {
        if (SecurityUtils.isAdmin()) {
            return;
        }
        DistUser currentUser = distAccessScopeService.getCurrentBoundUser();
        if (currentUser != null && currentUser.getLevel() == DistUserLevel.ADMIN) {
            return;
        }
        throw new ServiceException("仅总部账号可操作消息与通知全局配置");
    }
}
