package com.ruoyi.backend.controller.dist.report;

import com.ruoyi.backend.entity.dto.DistReportQueryDTO;
import com.ruoyi.backend.entity.vo.DistReportExportVO;
import com.ruoyi.backend.entity.vo.DistReportOverviewVO;
import com.ruoyi.backend.service.IDistReportCenterService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.poi.ExcelUtil;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/dist-report")
@RequiredArgsConstructor
public class DistReportCenterController {

    private final IDistReportCenterService distReportCenterService;

    @PreAuthorize("@ss.hasPermi('dist:report:list')")
    @PostMapping("/overview")
    public Result<DistReportOverviewVO> overview(@RequestBody(required = false) DistReportQueryDTO queryDTO) {
        return Result.success(distReportCenterService.getOverview(queryDTO == null ? new DistReportQueryDTO() : queryDTO));
    }

    @Log(title = "全网数据可视化报表中心", businessType = BusinessType.EXPORT)
    @PreAuthorize("@ss.hasPermi('dist:report:export')")
    @PostMapping("/export")
    public void export(HttpServletResponse response, DistReportQueryDTO queryDTO) {
        List<DistReportExportVO> exportList = distReportCenterService.listExportData(queryDTO == null ? new DistReportQueryDTO() : queryDTO);
        ExcelUtil<DistReportExportVO> util = new ExcelUtil<>(DistReportExportVO.class);
        util.exportExcel(response, exportList, "全网数据可视化报表");
    }
}
