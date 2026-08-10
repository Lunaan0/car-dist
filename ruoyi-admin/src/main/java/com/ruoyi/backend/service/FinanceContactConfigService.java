package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.FinanceContactConfigDTO;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.system.domain.SysConfig;
import com.ruoyi.system.service.ISysConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.regex.Pattern;

/** 统一维护 APP 银行还款指引展示的金融部联系方式。 */
@Service
@RequiredArgsConstructor
public class FinanceContactConfigService {

    public static final String CONTACT_NAME_KEY = "car.finance.contact-name";
    public static final String CONTACT_PHONE_KEY = "car.finance.contact-phone";
    private static final Pattern PHONE_PATTERN = Pattern.compile("^[0-9+()\\- ]{6,32}$");
    private static final String CONFIG_REMARK =
        "金融部维护；用于车主APP贷款还款指引，不得填写个人非工作联系方式。";

    private final ISysConfigService sysConfigService;

    public FinanceContactConfigDTO getConfig() {
        FinanceContactConfigDTO result = new FinanceContactConfigDTO();
        String contactName = trimToNull(sysConfigService.selectConfigByKey(CONTACT_NAME_KEY));
        String contactPhone = trimToNull(sysConfigService.selectConfigByKey(CONTACT_PHONE_KEY));
        result.setContactName(contactName);
        result.setContactPhone(contactPhone);
        result.setConfigured(contactName != null && contactPhone != null && PHONE_PATTERN.matcher(contactPhone).matches());
        return result;
    }

    /**
     * 两个配置必须在同一事务内更新，避免 APP 短暂读到新联系人和旧电话的组合。
     * Controller 的 Bean Validation 只覆盖 HTTP 入口，服务层仍保留同等校验供内部调用复用。
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateConfig(FinanceContactConfigDTO config) {
        if (config == null) {
            throw new ServiceException("金融部联系配置不能为空");
        }
        String contactName = trimToNull(config.getContactName());
        String contactPhone = trimToNull(config.getContactPhone());
        if (contactName == null || contactName.length() > 50) {
            throw new ServiceException("金融部联系人不能为空且不能超过50个字符");
        }
        if (contactPhone == null || !PHONE_PATTERN.matcher(contactPhone).matches()) {
            throw new ServiceException("金融部联系电话格式不正确");
        }
        saveConfig(CONTACT_NAME_KEY, "车主贷款金融部联系人", contactName);
        saveConfig(CONTACT_PHONE_KEY, "车主贷款金融部联系电话", contactPhone);
    }

    private void saveConfig(String key, String name, String value) {
        SysConfig stored = findStoredConfig(key);
        SysConfig config = stored == null ? new SysConfig() : stored;
        config.setConfigName(name);
        config.setConfigKey(key);
        config.setConfigValue(value);
        config.setConfigType("Y");
        config.setRemark(CONFIG_REMARK);
        if (config.getConfigId() == null) {
            config.setCreateBy(SecurityUtils.getUsername());
            sysConfigService.insertConfig(config);
        } else {
            config.setUpdateBy(SecurityUtils.getUsername());
            sysConfigService.updateConfig(config);
        }
    }

    private SysConfig findStoredConfig(String key) {
        SysConfig query = new SysConfig();
        query.setConfigKey(key);
        List<SysConfig> configs = sysConfigService.selectConfigList(query);
        return configs == null || configs.isEmpty() ? null : configs.get(0);
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
