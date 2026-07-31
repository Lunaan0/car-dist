package com.ruoyi.backend.controller.dist.equity;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.DistEquityGrantPageDTO;
import com.ruoyi.backend.entity.dto.DistEquityGrantSaveDTO;
import com.ruoyi.backend.entity.dto.DistEquityGrantRevokeDTO;
import com.ruoyi.backend.entity.dto.DistEquityTargetPageDTO;
import com.ruoyi.backend.entity.vo.DistEquityGrantExportVO;
import com.ruoyi.backend.entity.vo.DistEquitySummaryVO;
import com.ruoyi.backend.entity.vo.DistEquityTargetVO;
import com.ruoyi.backend.entity.vo.DistEquityGrantVO;
import com.ruoyi.backend.service.IDistEquityGrantService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.poi.ExcelUtil;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/dist-equity")
@RequiredArgsConstructor
public class DistEquityGrantController {

    private final IDistEquityGrantService distEquityGrantService;

    @PreAuthorize("@ss.hasPermi('dist:equity:list')")
    @PostMapping("/list")
    public Result<IPage<DistEquityGrantVO>> list(@RequestBody(required = false) DistEquityGrantPageDTO query) {
        return Result.success(distEquityGrantService.listPage(query == null ? new DistEquityGrantPageDTO() : query));
    }

    @PreAuthorize("@ss.hasPermi('dist:equity:query')")
    @GetMapping("/summary")
    public Result<DistEquitySummaryVO> summary() {
        return Result.success(distEquityGrantService.getSummary());
    }

    @PreAuthorize("@ss.hasPermi('dist:equity:query')")
    @PostMapping("/targets")
    public Result<IPage<DistEquityTargetVO>> targets(@RequestBody(required = false) DistEquityTargetPageDTO query) {
        return Result.success(distEquityGrantService.listTargetPage(query == null ? new DistEquityTargetPageDTO() : query));
    }

    @PreAuthorize("@ss.hasPermi('dist:equity:query')")
    @GetMapping("/{id}")
    public Result<DistEquityGrantVO> getInfo(@PathVariable Long id) {
        return Result.success(distEquityGrantService.getGrantInfo(id));
    }

    @Log(title = "股权期权管理", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:equity:add')")
    @PostMapping
    public Result<Void> add(@Valid @RequestBody DistEquityGrantSaveDTO dto) {
        distEquityGrantService.addGrant(dto);
        return Result.success();
    }

    @Log(title = "股权期权管理", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:equity:edit')")
    @PutMapping
    public Result<Void> edit(@Valid @RequestBody DistEquityGrantSaveDTO dto) {
        distEquityGrantService.editGrant(dto);
        return Result.success();
    }

    @Log(title = "股权期权作废", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:equity:remove')")
    @PutMapping("/revoke")
    public Result<Void> revoke(@Valid @RequestBody DistEquityGrantRevokeDTO dto) {
        distEquityGrantService.revokeGrant(dto);
        return Result.success();
    }

    @Log(title = "股权期权管理", businessType = BusinessType.EXPORT)
    @PreAuthorize("@ss.hasPermi('dist:equity:export')")
    @PostMapping("/export")
    public void export(HttpServletResponse response, DistEquityGrantPageDTO query) {
        List<DistEquityGrantExportVO> exportList = distEquityGrantService.listExportRows(
            query == null ? new DistEquityGrantPageDTO() : query);
        ExcelUtil<DistEquityGrantExportVO> util = new ExcelUtil<>(DistEquityGrantExportVO.class);
        util.exportExcel(response, exportList, "股权期权台账");
    }

}
