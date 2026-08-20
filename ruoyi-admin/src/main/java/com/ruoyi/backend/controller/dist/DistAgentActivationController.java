package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.service.AgentActivationService;
import com.ruoyi.backend.service.IDistContractSignRecordService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 后台代理开通向导和签约台账。 */
@RestController
@RequestMapping("/dist-agent-activation")
@RequiredArgsConstructor
public class DistAgentActivationController {
    private final AgentActivationService activationService;
    private final IDistContractSignRecordService contractService;

    @PreAuthorize("@ss.hasPermi('dist:agentActivation:list')")
    @GetMapping("/list")
    public Result<Page<Map<String, Object>>> list(Integer pageNum, Integer pageSize,
                                                  String status, String agentLevel) {
        return Result.success(activationService.listActivationPage(pageNum, pageSize, status, agentLevel));
    }

    @Log(title = "代理开通并发起经营协议", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:agentActivation:start')")
    @PostMapping("/{userId}/start")
    public Result<Object> start(@PathVariable Long userId) {
        activationService.ensurePreparing(userId);
        return Result.success(contractService.prepareRegionOperationContract(userId));
    }

    @Log(title = "暂停代理账号", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:agentActivation:suspend')")
    @PostMapping("/{userId}/suspend")
    public Result<Void> suspend(@PathVariable Long userId,
                                @RequestParam(defaultValue = "后台暂停") String reason) {
        activationService.suspend(userId, reason);
        return Result.success();
    }

}
