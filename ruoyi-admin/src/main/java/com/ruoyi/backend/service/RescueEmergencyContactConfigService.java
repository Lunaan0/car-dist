package com.ruoyi.backend.service;

import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.SysConfig;
import com.ruoyi.system.service.ISysConfigService;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 道路救援急救热线配置读取服务。
 *
 * <p>热线同时用于页面展示和小程序拨号，统一在服务端规范化为纯数字，
 * 避免各客户端自行清洗配置值后产生不一致的拨号行为。</p>
 */
@Service
@RequiredArgsConstructor
public class RescueEmergencyContactConfigService {

    static final String EMERGENCY_PHONE_CONFIG_KEY = "app.rescue.emergency-phone";
    static final String DEFAULT_EMERGENCY_PHONE = "4008889999";
    private static final String EMERGENCY_PHONE_CONFIG_NAME = "道路救援急救热线";
    private static final String EMERGENCY_PHONE_CONFIG_REMARK = "车主端道路救援页展示及一键呼叫使用；可填写手机号或固话/400号码。";

    private final ISysConfigService sysConfigService;

    /**
     * 服务启动时补齐默认配置。
     *
     * <p>历史环境不会自动执行新增 SQL，若只依赖迁移脚本会导致后台参数页缺少热线配置。
     * 这里只在键不存在时插入默认值，已有配置由运营人员维护，绝不能在启动时重置。</p>
     */
    @PostConstruct
    public void ensureDefaultConfig() {
        SysConfig query = new SysConfig();
        query.setConfigKey(EMERGENCY_PHONE_CONFIG_KEY);
        List<SysConfig> configList = sysConfigService.selectConfigList(query);
        if (configList != null && !configList.isEmpty()) {
            return;
        }
        SysConfig config = new SysConfig();
        config.setConfigName(EMERGENCY_PHONE_CONFIG_NAME);
        config.setConfigKey(EMERGENCY_PHONE_CONFIG_KEY);
        config.setConfigValue(DEFAULT_EMERGENCY_PHONE);
        config.setConfigType("N");
        config.setCreateBy("system");
        config.setRemark(EMERGENCY_PHONE_CONFIG_REMARK);
        sysConfigService.insertConfig(config);
    }

    /**
     * 获取可直接拨号的急救热线号码。
     *
     * <p>参数设置允许运营人员按 {@code 400-888-9999} 这类习惯格式录入，
     * 但接口只返回纯数字原始值。若配置缺失、为空或包含其他字符，必须回退默认值，
     * 以保证紧急页面在配置误填时仍可发起求助。</p>
     *
     * @return 仅包含数字的急救热线号码
     */
    public String getEmergencyPhone() {
        String configuredPhone = sysConfigService.selectConfigByKey(EMERGENCY_PHONE_CONFIG_KEY);
        String normalizedPhone = normalizePhone(configuredPhone);
        return normalizedPhone == null ? DEFAULT_EMERGENCY_PHONE : normalizedPhone;
    }

    static String normalizePhone(String phoneNumber) {
        if (StringUtils.isEmpty(phoneNumber)) {
            return null;
        }
        String compactPhone = phoneNumber.trim().replaceAll("[\\s-]", "");
        if (!compactPhone.matches("\\d{7,20}")) {
            return null;
        }
        return compactPhone;
    }
}
