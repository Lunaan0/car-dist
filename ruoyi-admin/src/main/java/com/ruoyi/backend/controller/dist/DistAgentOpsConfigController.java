package com.ruoyi.backend.controller.dist;

import com.ruoyi.backend.entity.domain.DistAgentSlaRule;
import com.ruoyi.backend.entity.domain.DistEquityValuation;
import com.ruoyi.backend.service.AgentOpsConfigService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 代理区域运营 SLA 和股权参考估值的后台配置。 */
@RestController
@RequestMapping("/dist-agent-ops-config")
@RequiredArgsConstructor
public class DistAgentOpsConfigController {
    private final AgentOpsConfigService opsConfigService;

    @PreAuthorize("@ss.hasPermi('dist:agentOps:list')")
    @GetMapping("/sla")
    public Result<List<DistAgentSlaRule>> slaRules() {
        return Result.success(opsConfigService.listSlaRules());
    }

    @Log(title = "代理运营SLA配置", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:agentOps:edit')")
    @PutMapping("/sla")
    public Result<Long> saveSla(@RequestBody DistAgentSlaRule rule) {
        return Result.success(opsConfigService.saveSla(rule));
    }

    @PreAuthorize("@ss.hasPermi('dist:agentOps:list')")
    @GetMapping("/equity-valuation")
    public Result<List<DistEquityValuation>> valuations() {
        return Result.success(opsConfigService.listValuations());
    }

    @Log(title = "股权期权参考估值", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:agentOps:valuation')")
    @PutMapping("/equity-valuation")
    public Result<Long> saveValuation(@RequestBody DistEquityValuation valuation) {
        return Result.success(opsConfigService.saveValuation(valuation));
    }
}
