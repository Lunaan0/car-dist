package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistAgentSlaRule;
import com.ruoyi.backend.entity.domain.DistEquityValuation;
import com.ruoyi.backend.mapper.DistAgentSlaRuleMapper;
import com.ruoyi.backend.mapper.DistEquityValuationMapper;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** 代理区域运营 SLA 和股权参考估值的后台配置。 */
@RestController
@RequestMapping("/dist-agent-ops-config")
@RequiredArgsConstructor
public class DistAgentOpsConfigController {
    private final DistAgentSlaRuleMapper slaMapper;
    private final DistEquityValuationMapper valuationMapper;

    @PreAuthorize("@ss.hasPermi('dist:agentOps:list')")
    @GetMapping("/sla")
    public Result<List<DistAgentSlaRule>> slaRules() {
        return Result.success(slaMapper.selectList(new LambdaQueryWrapper<DistAgentSlaRule>()
            .orderByAsc(DistAgentSlaRule::getBusinessType)));
    }

    @Log(title = "代理运营SLA配置", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:agentOps:edit')")
    @PutMapping("/sla")
    public Result<Long> saveSla(@RequestBody DistAgentSlaRule rule) {
        if (rule.getBusinessType() == null || rule.getStageCode() == null
            || rule.getThresholdMinutes() == null || rule.getThresholdMinutes() <= 0) {
            throw new ServiceException("业务类型、阶段和正数阈值不能为空");
        }
        rule.setUpdateBy(SecurityUtils.getUsername());
        if (rule.getId() == null) { rule.setCreateBy(SecurityUtils.getUsername()); slaMapper.insert(rule); }
        else slaMapper.updateById(rule);
        return Result.success(rule.getId());
    }

    @PreAuthorize("@ss.hasPermi('dist:agentOps:list')")
    @GetMapping("/equity-valuation")
    public Result<List<DistEquityValuation>> valuations() {
        return Result.success(valuationMapper.selectList(new LambdaQueryWrapper<DistEquityValuation>()
            .orderByDesc(DistEquityValuation::getValuationDate)));
    }

    @Log(title = "股权期权参考估值", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:agentOps:valuation')")
    @PutMapping("/equity-valuation")
    @Transactional(rollbackFor = Exception.class)
    public Result<Long> saveValuation(@RequestBody DistEquityValuation valuation) {
        if (valuation.getValuationDate() == null) valuation.setValuationDate(LocalDate.now());
        if (valuation.getReferenceUnitPrice() == null || valuation.getReferenceUnitPrice().signum() < 0) {
            throw new ServiceException("参考单价不能为负数");
        }
        if ("1".equals(valuation.getEnabled())) {
            valuationMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<DistEquityValuation>()
                .set(DistEquityValuation::getEnabled, "0"));
        }
        valuation.setCurrency(valuation.getCurrency() == null ? "CNY" : valuation.getCurrency());
        valuation.setUpdateBy(SecurityUtils.getUsername());
        if (valuation.getId() == null) { valuation.setCreateBy(SecurityUtils.getUsername()); valuationMapper.insert(valuation); }
        else valuationMapper.updateById(valuation);
        return Result.success(valuation.getId());
    }
}
