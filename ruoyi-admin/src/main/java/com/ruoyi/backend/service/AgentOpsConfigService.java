package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.entity.domain.DistAgentSlaRule;
import com.ruoyi.backend.entity.domain.DistEquityValuation;
import com.ruoyi.backend.mapper.DistAgentSlaRuleMapper;
import com.ruoyi.backend.mapper.DistEquityValuationMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * 代理区域运营配置服务。
 *
 * <p>该服务集中管理 SLA 阈值与股权参考估值的校验、审计字段和事务边界。当前只有一个持久化实现，
 * 且不存在跨模块替换需求，因此按项目约定保留为单一具体服务，不额外创建仅用于转发的接口。</p>
 */
@Service
@RequiredArgsConstructor
public class AgentOpsConfigService {

    private final DistAgentSlaRuleMapper slaMapper;
    private final DistEquityValuationMapper valuationMapper;

    public List<DistAgentSlaRule> listSlaRules() {
        return slaMapper.selectList(new LambdaQueryWrapper<DistAgentSlaRule>()
            .orderByAsc(DistAgentSlaRule::getBusinessType));
    }

    public Long saveSla(DistAgentSlaRule rule) {
        if (rule.getBusinessType() == null || rule.getStageCode() == null
            || rule.getThresholdMinutes() == null || rule.getThresholdMinutes() <= 0) {
            throw new ServiceException("业务类型、阶段和正数阈值不能为空");
        }
        String username = SecurityUtils.getUsername();
        rule.setUpdateBy(username);
        if (rule.getId() == null) {
            rule.setCreateBy(username);
            slaMapper.insert(rule);
        } else {
            slaMapper.updateById(rule);
        }
        return rule.getId();
    }

    public List<DistEquityValuation> listValuations() {
        return valuationMapper.selectList(new LambdaQueryWrapper<DistEquityValuation>()
            .orderByDesc(DistEquityValuation::getValuationDate));
    }

    /**
     * 保存股权参考估值。
     *
     * <p>启用新估值前必须先停用历史记录，两个写操作需要处于同一事务，避免并发异常时留下多条启用记录。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public Long saveValuation(DistEquityValuation valuation) {
        if (valuation.getValuationDate() == null) {
            valuation.setValuationDate(LocalDate.now());
        }
        if (valuation.getReferenceUnitPrice() == null || valuation.getReferenceUnitPrice().signum() < 0) {
            throw new ServiceException("参考单价不能为负数");
        }
        if ("1".equals(valuation.getEnabled())) {
            valuationMapper.update(null, new LambdaUpdateWrapper<DistEquityValuation>()
                .set(DistEquityValuation::getEnabled, "0"));
        }
        valuation.setCurrency(valuation.getCurrency() == null ? "CNY" : valuation.getCurrency());
        String username = SecurityUtils.getUsername();
        valuation.setUpdateBy(username);
        if (valuation.getId() == null) {
            valuation.setCreateBy(username);
            valuationMapper.insert(valuation);
        } else {
            valuationMapper.updateById(valuation);
        }
        return valuation.getId();
    }
}
