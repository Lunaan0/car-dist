package com.ruoyi.server.support;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.ruoyi.server.entity.domain.DistMessageNotifyTemplate;
import com.ruoyi.server.entity.dto.DistMessageNotifyConfigDTO;
import com.ruoyi.server.entity.dto.DistMessageNotifySceneDTO;
import com.ruoyi.server.mapper.DistMessageNotifyTemplateMapper;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 通知渠道模板表的查询和持久化组件。 */
@Component
@RequiredArgsConstructor
public class MessageNotifyTemplateStore {

    private static final String CHANNEL_SMS = "sms";
    private static final String CHANNEL_WECHAT = "wechat";

    private final DistMessageNotifyTemplateMapper templateMapper;
    private final MessageNotifyConfigAssembler assembler;

    public Map<String, DistMessageNotifyTemplate> loadSmsTemplateMap() {
        return loadTemplateMap(CHANNEL_SMS);
    }

    public Map<String, DistMessageNotifyTemplate> loadWechatTemplateMap() {
        return loadTemplateMap(CHANNEL_WECHAT);
    }

    public ArrayList<String> buildSmsTemplateScenes() {
        return buildTemplateScenes(CHANNEL_SMS);
    }

    public ArrayList<String> buildWechatTemplateScenes() {
        return buildTemplateScenes(CHANNEL_WECHAT);
    }

    /** 保存时重建当前固定场景的短信和微信模板投影，不保留历史孤儿记录。 */
    public void syncTemplateTables(DistMessageNotifyConfigDTO persistConfig) {
        List<String> sceneCodes = persistConfig.getSceneConfigs().stream()
            .map(DistMessageNotifySceneDTO::getSceneCode)
            .filter(StringUtils::isNotEmpty)
            .collect(Collectors.toList());
        if (sceneCodes.isEmpty()) {
            return;
        }
        templateMapper.delete(Wrappers.<DistMessageNotifyTemplate>lambdaQuery()
            .in(DistMessageNotifyTemplate::getSceneCode, sceneCodes));
        String username = SecurityUtils.getUsername();
        for (DistMessageNotifySceneDTO sceneDTO : persistConfig.getSceneConfigs()) {
            insertTemplate(toTemplateEntity(sceneDTO, CHANNEL_SMS), username);
            insertTemplate(toTemplateEntity(sceneDTO, CHANNEL_WECHAT), username);
        }
    }

    private void insertTemplate(DistMessageNotifyTemplate template, String username) {
        template.setCreateBy(username);
        template.setUpdateBy(username);
        templateMapper.insert(template);
    }

    private Map<String, DistMessageNotifyTemplate> loadTemplateMap(String channelType) {
        return templateMapper.selectList(Wrappers.<DistMessageNotifyTemplate>lambdaQuery()
                .eq(DistMessageNotifyTemplate::getChannelType, channelType)
                .orderByAsc(DistMessageNotifyTemplate::getSortOrder, DistMessageNotifyTemplate::getId))
            .stream()
            .filter(item -> item != null && StringUtils.isNotEmpty(item.getSceneCode()))
            .collect(Collectors.toMap(
                DistMessageNotifyTemplate::getSceneCode,
                Function.identity(),
                (left, right) -> left,
                LinkedHashMap::new));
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
            template.setTemplateEnabled(assembler.boolToInt(dto.getSmsEnabled()));
            template.setSignName(dto.getSmsSignName());
            template.setTemplateCode(dto.getSmsTemplateCode());
            template.setContentExample(dto.getSmsContentExample());
        } else {
            template.setTemplateEnabled(assembler.boolToInt(dto.getWechatEnabled()));
            template.setTemplateCode(dto.getWechatTemplateId());
            template.setPagePath(dto.getWechatPagePath());
            template.setContentExample(dto.getWechatContentExample());
        }
        return template;
    }

    private ArrayList<String> buildTemplateScenes(String channelType) {
        Set<String> scenes = new LinkedHashSet<>();
        templateMapper.selectList(Wrappers.<DistMessageNotifyTemplate>lambdaQuery()
                .eq(DistMessageNotifyTemplate::getChannelType, channelType)
                .eq(DistMessageNotifyTemplate::getTemplateEnabled, 1)
                .orderByAsc(DistMessageNotifyTemplate::getSortOrder, DistMessageNotifyTemplate::getId))
            .stream()
            .map(DistMessageNotifyTemplate::getSceneCode)
            .filter(StringUtils::isNotEmpty)
            .forEach(scenes::add);
        return new ArrayList<>(scenes);
    }
}
