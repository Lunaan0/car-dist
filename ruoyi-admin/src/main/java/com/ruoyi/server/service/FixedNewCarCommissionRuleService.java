package com.ruoyi.server.service;

import com.ruoyi.server.support.*;

import com.ruoyi.server.entity.dto.DeliveryRuleConfigDTO;
import com.ruoyi.server.entity.dto.FixedNewCarCommissionRuleDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/** 财务中心的新车固定分佣子配置服务，避免财务修改无关的全网规则。 */
@Service
@RequiredArgsConstructor
public class FixedNewCarCommissionRuleService {

    private final FinanceSensitiveAccessPolicy accessPolicy;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;

    public FixedNewCarCommissionRuleDTO getRule() {
        accessPolicy.assertFinanceAccess();
        return from(deliveryRuleConfigService.getConfig());
    }

    public void saveRule(FixedNewCarCommissionRuleDTO dto) {
        accessPolicy.assertFinanceAccess();
        DeliveryRuleConfigDTO fullRule = deliveryRuleConfigService.getConfig();
        fullRule.setSalesmanDirectRewardCents(dto.getSalesmanDirectRewardCents());
        fullRule.setStoreDirectRewardCents(dto.getStoreDirectRewardCents());
        fullRule.setStoreAssistRewardCents(dto.getStoreAssistRewardCents());
        fullRule.setManagerRewardCents(dto.getManagerRewardCents());
        fullRule.setProvinceCarDividendCents(dto.getProvinceCarDividendCents());
        fullRule.setCityCarDividendCents(dto.getCityCarDividendCents());
        fullRule.setDistrictCarDividendCents(dto.getDistrictCarDividendCents());
        fullRule.setManagerTargetOrderCount(dto.getManagerTargetOrderCount());
        // 固定新车分佣由财务维护该子配置时必然启用；历史生效时间仍由统一配置服务维护。
        fullRule.setFixedNewCarCommissionEnabled(true);
        deliveryRuleConfigService.saveConfig(fullRule);
    }

    /** 订单快照、结算服务共用的无权限映射入口。 */
    public FixedNewCarCommissionRuleDTO currentRuleForSnapshot() {
        return from(deliveryRuleConfigService.getConfig());
    }

    public String ruleVersion(FixedNewCarCommissionRuleDTO rule) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("salesman", rule.getSalesmanDirectRewardCents());
        values.put("storeDirect", rule.getStoreDirectRewardCents());
        values.put("storeAssist", rule.getStoreAssistRewardCents());
        values.put("manager", rule.getManagerRewardCents());
        values.put("province", rule.getProvinceCarDividendCents());
        values.put("city", rule.getCityCarDividendCents());
        values.put("district", rule.getDistrictCarDividendCents());
        values.put("managerTarget", rule.getManagerTargetOrderCount());
        return "FIXED-" + Integer.toUnsignedString(values.toString().hashCode(), 16).toUpperCase();
    }

    private FixedNewCarCommissionRuleDTO from(DeliveryRuleConfigDTO config) {
        FixedNewCarCommissionRuleDTO dto = new FixedNewCarCommissionRuleDTO();
        dto.setFixedNewCarCommissionEnabled(config.getFixedNewCarCommissionEnabled() == null
            || Boolean.TRUE.equals(config.getFixedNewCarCommissionEnabled()));
        dto.setSalesmanDirectRewardCents(defaultValue(config.getSalesmanDirectRewardCents(), 500000L));
        dto.setStoreDirectRewardCents(defaultValue(config.getStoreDirectRewardCents(), 500000L));
        dto.setStoreAssistRewardCents(defaultValue(config.getStoreAssistRewardCents(), 100000L));
        dto.setManagerRewardCents(defaultValue(config.getManagerRewardCents(), 100000L));
        dto.setProvinceCarDividendCents(defaultValue(config.getProvinceCarDividendCents(), 50000L));
        dto.setCityCarDividendCents(defaultValue(config.getCityCarDividendCents(), 50000L));
        dto.setDistrictCarDividendCents(defaultValue(config.getDistrictCarDividendCents(), 50000L));
        dto.setManagerTargetOrderCount(config.getManagerTargetOrderCount() == null ? 3 : config.getManagerTargetOrderCount());
        dto.setRuleVersion(ruleVersion(dto));
        return dto;
    }

    private long defaultValue(Long value, long fallback) {
        return value == null ? fallback : value;
    }
}
