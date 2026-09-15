package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.config.ContractSignProperties;
import com.ruoyi.backend.config.TencentEssProperties;
import com.ruoyi.backend.entity.domain.DistContractFlowConfig;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.ruoyi.backend.entity.domain.DistElectronicSignChannelConfig;
import com.ruoyi.backend.mapper.DistContractFlowConfigMapper;
import com.ruoyi.backend.mapper.DistElectronicSignChannelConfigMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 根据合同类型和主体选择电子签渠道。只在创建合同记录时调用，选择结果随后写入合同快照。
 */
@Service
@RequiredArgsConstructor
public class ElectronicSignChannelRoutingService {
    public static final String TENCENT_ESS = "tencent_ess";
    public static final String LOCAL_SIMULATION = "local_simulation";

    private final DistElectronicSignChannelConfigMapper channelMapper;
    private final DistContractFlowConfigMapper flowConfigMapper;
    private final TencentEssProperties tencentEssProperties;
    private final ContractSignProperties contractSignProperties;
    private final ElectronicSignProviderRegistry providerRegistry;
    private final ContractFlowConfigResolver flowConfigResolver;

    /** 解析并冻结新合同的渠道与流程配置；已有冻结结果绝不覆盖。 */
    public void freezeForNewRecord(DistContractSignRecord record, Long matchedCompanyId) {
        if (record == null || record.getContractType() == null) {
            throw new ServiceException("合同类型不能为空，无法选择电子签渠道");
        }
        if (record.getElectronicSignChannelConfigId() != null || StringUtils.isNotEmpty(record.getProviderCode())) {
            return;
        }
        List<DistElectronicSignChannelConfig> matched = findEnabled(record.getContractType().getValue(), matchedCompanyId);
        if (!matched.isEmpty()) {
            DistElectronicSignChannelConfig selected = matched.get(0);
            if (!TENCENT_ESS.equals(selected.getProviderCode())) {
                throw new ServiceException("当前渠道配置不支持的电子签提供方：" + selected.getProviderCode());
            }
            List<String> blockers = tencentReadinessBlockers();
            if (!blockers.isEmpty()) {
                throw new ServiceException("腾讯电子签渠道已启用但当前不可用：" + String.join("；", blockers));
            }
            DistContractFlowConfig flow = requirePublishedFlow(selected);
            record.setProviderCode(TENCENT_ESS);
            record.setElectronicSignChannelConfigId(selected.getId());
            record.setElectronicSignChannelVersion(selected.getVersionNo());
            record.setElectronicSignChannelSnapshot("{\"configCode\":\"" + selected.getConfigCode()
                + "\",\"versionNo\":" + selected.getVersionNo() + ",\"providerCode\":\"tencent_ess\"}");
            // 流程配置是模板版本的唯一来源，不能让旧模板表覆盖已启动渠道关联的版本。
            record.setTemplateCode(flow.getTemplateCode());
            record.setTemplateVersion(flow.getTemplateVersion());
            flowConfigResolver.freeze(record, flow);
            return;
        }
        if (isSimulationPermitted()) {
            record.setProviderCode(LOCAL_SIMULATION);
            record.setElectronicSignChannelVersion(0);
            record.setElectronicSignChannelSnapshot("{\"providerCode\":\"local_simulation\",\"reason\":\"no_enabled_tencent_channel\"}");
            return;
        }
        throw new ServiceException(contractSignProperties.isProductionProfile()
            ? "当前合同类型和主体未启用腾讯电子签，生产环境禁止模拟签署，请联系管理员启用渠道"
            : "当前环境未启用可用电子签渠道，请配置腾讯电子签或显式开启测试模拟");
    }

    public List<String> tencentReadinessBlockers() {
        List<String> blockers = new ArrayList<>();
        if (!providerRegistry.supports(TENCENT_ESS)) blockers.add("腾讯电子签提供方未注册");
        if (!tencentEssProperties.isEnabled()) blockers.add("未设置 TENCENT_ESS_ENABLED=true");
        if (StringUtils.isEmpty(tencentEssProperties.getSecretId()) || StringUtils.isEmpty(tencentEssProperties.getSecretKey())) blockers.add("未配置腾讯 API 凭证");
        if (StringUtils.isEmpty(tencentEssProperties.getCallbackVerifyToken()) || StringUtils.isEmpty(tencentEssProperties.getCallbackEncryptionKey())) blockers.add("未配置腾讯回调安全参数");
        if (StringUtils.isEmpty(tencentEssProperties.getAppJumpUrl())) blockers.add("未配置 TENCENT_ESS_APP_JUMP_URL");
        if (tencentEssProperties.isSimulationEnabled()) blockers.add("真实腾讯渠道启用时必须关闭 TENCENT_ESS_SIMULATION_ENABLED");
        return blockers;
    }

    public boolean isSimulationPermitted() {
        return !contractSignProperties.isProductionProfile()
            && tencentEssProperties.isSimulationEnabled() && tencentEssProperties.isSimulationAllowed();
    }

    private List<DistElectronicSignChannelConfig> findEnabled(String contractType, Long companyId) {
        return channelMapper.selectList(new LambdaQueryWrapper<DistElectronicSignChannelConfig>()
            .eq(DistElectronicSignChannelConfig::getContractType, contractType)
            .eq(DistElectronicSignChannelConfig::getStatus, "ENABLED"))
            .stream().filter(item -> "GLOBAL".equalsIgnoreCase(item.getScopeType())
                || ("COMPANY".equalsIgnoreCase(item.getScopeType()) && java.util.Objects.equals(item.getCompanyId(), companyId)))
            .sorted(Comparator.comparingInt((DistElectronicSignChannelConfig item) -> "COMPANY".equalsIgnoreCase(item.getScopeType()) ? 1 : 0).reversed()
                .thenComparing(DistElectronicSignChannelConfig::getPriority, Comparator.nullsFirst(Integer::compareTo)).reversed()
                .thenComparing(DistElectronicSignChannelConfig::getVersionNo, Comparator.nullsFirst(Integer::compareTo)).reversed())
            .toList();
    }

    private DistContractFlowConfig requirePublishedFlow(DistElectronicSignChannelConfig selected) {
        DistContractFlowConfig flow = flowConfigMapper.selectById(selected.getFlowConfigId());
        if (flow == null || !"PUBLISHED".equals(flow.getStatus()) || !TENCENT_ESS.equals(flow.getProviderCode())) {
            throw new ServiceException("渠道关联的腾讯电子签流程配置未发布或不可用");
        }
        return flow;
    }
}
