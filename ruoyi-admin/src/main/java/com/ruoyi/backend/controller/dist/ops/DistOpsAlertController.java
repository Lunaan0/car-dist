package com.ruoyi.backend.controller.dist.ops;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistOpsWarningRecord;
import com.ruoyi.backend.entity.dto.DistOpsTracePageDTO;
import com.ruoyi.backend.entity.dto.DistOpsWarningPageDTO;
import com.ruoyi.backend.entity.vo.DistOpsTraceVO;
import com.ruoyi.backend.entity.vo.DistOpsWarningSummaryVO;
import com.ruoyi.backend.service.IDistOpsAlertService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/dist-ops-alert")
@RequiredArgsConstructor
public class DistOpsAlertController {

    private final IDistOpsAlertService distOpsAlertService;

    @PreAuthorize("@ss.hasPermi('dist:opsAlert:query')")
    @GetMapping("/warning/summary")
    public Result<DistOpsWarningSummaryVO> warningSummary() {
        return Result.success(distOpsAlertService.getWarningSummary());
    }

    @PreAuthorize("@ss.hasPermi('dist:opsAlert:query')")
    @PostMapping("/warning/list")
    public Result<IPage<DistOpsWarningRecord>> warningList(@RequestBody(required = false) DistOpsWarningPageDTO query) {
        return Result.success(distOpsAlertService.listWarningPage(query == null ? new DistOpsWarningPageDTO() : query));
    }

    @Log(title = "异常预警与运维管控", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:opsAlert:refresh')")
    @PostMapping("/warning/refresh")
    public Result<Void> refreshWarnings() {
        distOpsAlertService.refreshWarnings();
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:opsAlert:query')")
    @PostMapping("/trace/list")
    public Result<IPage<DistOpsTraceVO>> traceList(@RequestBody(required = false) DistOpsTracePageDTO query) {
        return Result.success(distOpsAlertService.listTracePage(query == null ? new DistOpsTracePageDTO() : query));
    }
}
