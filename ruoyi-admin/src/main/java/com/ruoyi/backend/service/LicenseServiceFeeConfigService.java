package com.ruoyi.backend.service;

import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.system.domain.SysConfig;
import com.ruoyi.system.service.ISysConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** 统一维护试算和新订单快照使用的上牌服务费。 */
@Service
@RequiredArgsConstructor
public class LicenseServiceFeeConfigService {

    public static final String CONFIG_KEY = "car.default-license-service-fee-cents";
    private static final long MAX_FEE_CENTS = 1_000_000_000L;
    private static final String CONFIG_NAME = "新车报价上牌服务费";
    private static final String CONFIG_REMARK = "牌证部门维护，单位分；保存后影响新的试算和新订单，历史订单仍使用下单快照。";

    private final ISysConfigService sysConfigService;

    public long getLicenseServiceFeeCents() {
        Long configuredFee = getConfiguredLicenseServiceFeeCents();
        if (configuredFee == null) {
            throw new ServiceException("上牌服务费尚未配置，请联系牌证部门完成配置后再试算");
        }
        return configuredFee;
    }

    /** null 表示从未配置；0 表示牌证部门明确设置为免费。 */
    public Long getConfiguredLicenseServiceFeeCents() {
        String configuredValue = sysConfigService.selectConfigByKey(CONFIG_KEY);
        if (configuredValue == null || configuredValue.isBlank()) {
            return null;
        }
        try {
            long feeCents = Long.parseLong(configuredValue.trim());
            if (!isInRange(feeCents)) {
                throw new ServiceException("上牌服务费配置超出允许范围，请联系牌证部门修正");
            }
            return feeCents;
        } catch (NumberFormatException exception) {
            // 错误配置不能被静默当作免费，否则会生成金额错误的新订单。
            throw new ServiceException("上牌服务费配置不合法，请联系牌证部门修正");
        }
    }

    public void updateLicenseServiceFeeCents(Long feeCents) {
        if (feeCents == null || !isInRange(feeCents)) {
            throw new ServiceException("上牌服务费必须在0至1000万元之间");
        }
        SysConfig storedConfig = findStoredConfig();
        SysConfig config = buildConfig(storedConfig == null ? new SysConfig() : storedConfig, feeCents);
        if (config.getConfigId() == null) {
            config.setCreateBy(SecurityUtils.getUsername());
            sysConfigService.insertConfig(config);
        } else {
            config.setUpdateBy(SecurityUtils.getUsername());
            sysConfigService.updateConfig(config);
        }
    }

    private SysConfig findStoredConfig() {
        SysConfig query = new SysConfig();
        query.setConfigKey(CONFIG_KEY);
        List<SysConfig> configs = sysConfigService.selectConfigList(query);
        return configs == null || configs.isEmpty() ? null : configs.get(0);
    }

    private SysConfig buildConfig(SysConfig config, long feeCents) {
        config.setConfigName(CONFIG_NAME);
        config.setConfigKey(CONFIG_KEY);
        config.setConfigValue(String.valueOf(feeCents));
        config.setConfigType("Y");
        config.setRemark(CONFIG_REMARK);
        return config;
    }

    private boolean isInRange(long feeCents) {
        return feeCents >= 0L && feeCents <= MAX_FEE_CENTS;
    }
}
