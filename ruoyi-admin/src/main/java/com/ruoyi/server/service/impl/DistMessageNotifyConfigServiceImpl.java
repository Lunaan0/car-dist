package com.ruoyi.server.service.impl;

import com.ruoyi.server.support.*;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.ruoyi.server.entity.domain.DistMessageNotifyConfig;
import com.ruoyi.server.entity.domain.DistMessageNotifyScene;
import com.ruoyi.server.entity.domain.DistMessageNotifyTemplate;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.DistMessageNotifyConfigDTO;
import com.ruoyi.server.entity.dto.DistMessageNotifySceneDTO;
import com.ruoyi.server.entity.dto.DistMessageNotifyTestSmsDTO;
import com.ruoyi.server.enums.DistUserLevel;
import com.ruoyi.server.mapper.DistMessageNotifyConfigMapper;
import com.ruoyi.server.mapper.DistMessageNotifySceneMapper;
import com.ruoyi.server.service.DistAccessScopeService;
import com.ruoyi.server.service.IDistMessageNotifyConfigService;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class DistMessageNotifyConfigServiceImpl implements IDistMessageNotifyConfigService {

    private static final String CONFIG_CODE = "global";
    private static final String NOTICE_BAR_CONFIG_KEY = "app.auth.noticeBarText";
    private static final String NOTICE_BAR_CONFIG_NAME = "App公告栏文案";
    private static final String NOTICE_BAR_CONFIG_REMARK = "App 首页公告栏滚动展示文案";
    private static final String CONFIG_NAME = "消息与通知全局配置";
    private static final String CONFIG_REMARK = "统一配置APP推送与短信消息通知；微信通道默认关闭并保留兼容逻辑";

    private final DistMessageNotifyConfigMapper distMessageNotifyConfigMapper;
    private final DistMessageNotifySceneMapper distMessageNotifySceneMapper;
    private final MessageNotifyConfigAssembler configAssembler;
    private final MessageNotifyTemplateStore templateStore;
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
        String noticeBarText = loadNoticeBarText();
        DistMessageNotifyConfig dbConfig = distMessageNotifyConfigMapper.selectOne(
            Wrappers.<DistMessageNotifyConfig>lambdaQuery()
                .eq(DistMessageNotifyConfig::getConfigCode, CONFIG_CODE)
                .last("limit 1"));
        List<DistMessageNotifyScene> dbScenes = dbConfig == null
            ? new ArrayList<>()
            : distMessageNotifySceneMapper.selectList(Wrappers.<DistMessageNotifyScene>lambdaQuery()
                .eq(DistMessageNotifyScene::getConfigId, dbConfig.getId())
                .orderByAsc(DistMessageNotifyScene::getSortOrder, DistMessageNotifyScene::getId));
        Map<String, DistMessageNotifyTemplate> smsTemplateMap = templateStore.loadSmsTemplateMap();
        Map<String, DistMessageNotifyTemplate> wechatTemplateMap = templateStore.loadWechatTemplateMap();
        DistMessageNotifyConfigDTO config = configAssembler.mergeWithDefault(
            dbConfig, dbScenes, smsTemplateMap, wechatTemplateMap, noticeBarText);

        // 通道“已配置”状态来自外部能力和有效模板，不与页面保存的开关混为一谈。
        config.setAliyunConfigured(aliyunSmsService.isConfigured());
        config.setAliyunSignName(aliyunSmsService.getSignName());
        Set<String> providerTemplateScenes = aliyunSmsService.getConfiguredSceneCodes();
        if (providerTemplateScenes == null) {
            providerTemplateScenes = Set.of();
        }
        LinkedHashSet<String> availableSmsTemplateScenes = new LinkedHashSet<>();
        for (DistMessageNotifySceneDTO scene : config.getSceneConfigs()) {
            String providerTemplateCode = aliyunSmsService.getSceneTemplateCode(scene.getSceneCode());
            scene.setSmsProviderTemplateCode(providerTemplateCode);
            // 页面统计的是可用于该场景的模板，而不是已启用的短信通道；开关状态单独展示。
            if (StringUtils.isNotEmpty(scene.getSmsTemplateCode())
                || providerTemplateScenes.contains(scene.getSceneCode())) {
                availableSmsTemplateScenes.add(scene.getSceneCode());
            }
        }
        config.setAliyunTemplateScenes(new ArrayList<>(availableSmsTemplateScenes));
        ArrayList<String> wechatTemplateScenes = templateStore.buildWechatTemplateScenes();
        config.setWechatConfigured(StringUtils.isNotEmpty(weChatProperties.getAppId())
            && StringUtils.isNotEmpty(weChatProperties.getAppSecret())
            && !wechatTemplateScenes.isEmpty());
        config.setWechatTemplateScenes(wechatTemplateScenes);
        return config;
    }

    /**
     * 保存消息通知配置：先落全局主配置，再按规范化后的场景配置重建场景表，并同步渠道模板表。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveConfig(DistMessageNotifyConfigDTO dto) {
        assertHeadquartersOperator();
        configAssembler.validate(dto);
        DistMessageNotifyConfigDTO persistConfig = configAssembler.normalizePersistConfig(dto);

        DistMessageNotifyConfig dbConfig = distMessageNotifyConfigMapper.selectOne(
            Wrappers.<DistMessageNotifyConfig>lambdaQuery()
                .eq(DistMessageNotifyConfig::getConfigCode, CONFIG_CODE)
                .last("limit 1"));
        boolean insert = dbConfig == null;
        if (insert) {
            dbConfig = new DistMessageNotifyConfig();
            dbConfig.setConfigCode(CONFIG_CODE);
            dbConfig.setCreateBy(SecurityUtils.getUsername());
        } else {
            dbConfig.setUpdateBy(SecurityUtils.getUsername());
        }
        dbConfig.setConfigName(CONFIG_NAME);
        dbConfig.setConfigEnabled(configAssembler.boolToInt(persistConfig.getConfigEnabled()));
        dbConfig.setAppPushEnabled(configAssembler.boolToInt(persistConfig.getAppPushEnabled()));
        dbConfig.setSmsEnabled(configAssembler.boolToInt(persistConfig.getSmsEnabled()));
        dbConfig.setWechatEnabled(configAssembler.boolToInt(persistConfig.getWechatEnabled()));
        dbConfig.setRemark(CONFIG_REMARK);
        if (insert) {
            distMessageNotifyConfigMapper.insert(dbConfig);
        } else {
            distMessageNotifyConfigMapper.updateById(dbConfig);
        }

        // 固定场景整体重建，防止历史版本字段残留并确保三张配置表保持同一份快照。
        distMessageNotifySceneMapper.delete(Wrappers.<DistMessageNotifyScene>lambdaQuery()
            .eq(DistMessageNotifyScene::getConfigId, dbConfig.getId()));
        String username = SecurityUtils.getUsername();
        for (DistMessageNotifySceneDTO sceneDTO : persistConfig.getSceneConfigs()) {
            DistMessageNotifyScene scene = configAssembler.toSceneEntity(dbConfig.getId(), sceneDTO);
            scene.setCreateBy(username);
            scene.setUpdateBy(username);
            distMessageNotifySceneMapper.insert(scene);
        }
        templateStore.syncTemplateTables(persistConfig);
        syncNoticeBarConfig(persistConfig.getNoticeBarText());
    }

    /**
     * 发送一次性测试短信。测试动作显式触发且受总部编辑权限保护，不受正式推送开关影响。
     * 模板优先级为请求指定值、场景数据库覆盖值、阿里云服务端场景模板。
     */
    @Override
    public AliyunSmsSendResult sendTestSms(DistMessageNotifyTestSmsDTO dto) {
        if (dto == null) {
            throw new ServiceException("测试短信参数不能为空");
        }
        DistMessageNotifyConfigDTO config = getRuntimeConfig();
        if (!aliyunSmsService.isConfigured()) {
            throw new ServiceException("阿里云短信服务未就绪，请检查服务启用状态、凭据、签名和区域配置");
        }
        if (StringUtils.isNotEmpty(dto.getSceneCode())) {
            DistMessageNotifySceneDTO scene = config.getSceneConfigs().stream()
                .filter(item -> dto.getSceneCode().equals(item.getSceneCode()))
                .findFirst()
                .orElseThrow(() -> new ServiceException("未找到通知场景配置: " + dto.getSceneCode()));
            String templateCode = StringUtils.isNotEmpty(dto.getTemplateCode())
                ? dto.getTemplateCode()
                : (StringUtils.isNotEmpty(scene.getSmsTemplateCode())
                    ? scene.getSmsTemplateCode() : scene.getSmsProviderTemplateCode());
            if (StringUtils.isEmpty(templateCode)) {
                throw new ServiceException(scene.getSceneName() + "尚未配置短信模板编码");
            }
            return aliyunSmsService.sendSms(
                dto.getPhoneNumber(), templateCode, dto.getTemplateParams(), dto.getOutId());
        }
        if (StringUtils.isEmpty(dto.getTemplateCode())) {
            throw new ServiceException("测试短信未指定场景时，必须传入模板编码");
        }
        return aliyunSmsService.sendSms(
            dto.getPhoneNumber(), dto.getTemplateCode(), dto.getTemplateParams(), dto.getOutId());
    }

    /**
     * 运行时短信发送入口：优先使用当前场景配置中的模板编码，未配置时再回退到阿里云按场景查模板。
     */
    @Override
    public AliyunSmsSendResult sendSceneSms(String sceneCode, String phoneNumber,
                                             Map<String, String> templateParams, String outId) {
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

    private String loadNoticeBarText() {
        String noticeBarText = sysConfigService.selectConfigByKey(NOTICE_BAR_CONFIG_KEY);
        return StringUtils.isNotEmpty(noticeBarText) ? noticeBarText.trim() : StringUtils.EMPTY;
    }

    private void syncNoticeBarConfig(String noticeBarText) {
        String normalizedText = StringUtils.isNotEmpty(noticeBarText)
            ? noticeBarText.trim() : StringUtils.EMPTY;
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

    /**
     * 统一校验全局开关、场景开关和短信渠道开关，只有全部打开才允许发短信。
     */
    private DistMessageNotifySceneDTO assertSceneSmsEnabled(
        DistMessageNotifyConfigDTO config, String sceneCode
    ) {
        if (StringUtils.isEmpty(sceneCode)) {
            throw new ServiceException("通知场景编码不能为空");
        }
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
