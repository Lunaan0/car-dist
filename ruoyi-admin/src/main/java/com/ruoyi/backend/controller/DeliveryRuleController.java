package com.ruoyi.backend.controller;

import com.ruoyi.backend.entity.dto.DeliveryRuleConfigDTO;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.system.domain.SysConfig;
import com.ruoyi.system.service.ISysConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/dist/delivery-rule")
@RequiredArgsConstructor
public class DeliveryRuleController {

    private static final String INDEPENDENT_ENABLED_KEY = "dist.delivery.independent.enabled";
    private static final String EMPLOYEE_PRIORITY_ENABLED_KEY = "dist.delivery.employee.priority.enabled";

    private final ISysConfigService sysConfigService;

    @PreAuthorize("@ss.hasPermi('dist:deliveryRule:query')")
    @GetMapping
    public Result<DeliveryRuleConfigDTO> getConfig() {
        DeliveryRuleConfigDTO dto = new DeliveryRuleConfigDTO();
        dto.setIndependentEnabled(Boolean.parseBoolean(sysConfigService.selectConfigByKey(INDEPENDENT_ENABLED_KEY)));
        dto.setEmployeePriorityEnabled(Boolean.parseBoolean(sysConfigService.selectConfigByKey(EMPLOYEE_PRIORITY_ENABLED_KEY)));
        return Result.success(dto);
    }

    @PreAuthorize("@ss.hasPermi('dist:deliveryRule:edit')")
    @Log(title = "交付规则配置", businessType = BusinessType.UPDATE)
    @PutMapping
    public Result<Void> saveConfig(@Validated @RequestBody DeliveryRuleConfigDTO dto) {
        upsertConfig(INDEPENDENT_ENABLED_KEY, "交付费独立结算开关", String.valueOf(dto.getIndependentEnabled()),
            "控制交付服务费是否按独立规则处理");
        upsertConfig(EMPLOYEE_PRIORITY_ENABLED_KEY, "正式员工优先承接开关", String.valueOf(dto.getEmployeePriorityEnabled()),
            "控制门店正式员工是否优先承接交付服务费");
        return Result.success();
    }

    private void upsertConfig(String configKey, String configName, String configValue, String remark) {
        SysConfig query = new SysConfig();
        query.setConfigKey(configKey);
        List<SysConfig> configs = sysConfigService.selectConfigList(query);
        SysConfig config = configs.isEmpty() ? new SysConfig() : configs.get(0);
        config.setConfigKey(configKey);
        config.setConfigName(configName);
        config.setConfigValue(configValue);
        config.setConfigType("Y");
        config.setRemark(remark);
        if (config.getConfigId() == null) {
            config.setCreateBy(SecurityUtils.getUsername());
            sysConfigService.insertConfig(config);
        } else {
            config.setUpdateBy(SecurityUtils.getUsername());
            sysConfigService.updateConfig(config);
        }
    }
}
