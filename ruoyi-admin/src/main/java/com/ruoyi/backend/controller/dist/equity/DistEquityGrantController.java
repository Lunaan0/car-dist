package com.ruoyi.backend.controller.dist.equity;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistEquityGrant;
import com.ruoyi.backend.entity.dto.DistEquityGrantPageDTO;
import com.ruoyi.backend.entity.dto.DistEquityGrantSaveDTO;
import com.ruoyi.backend.entity.dto.DistEquityTargetPageDTO;
import com.ruoyi.backend.entity.vo.DistEquityGrantExportVO;
import com.ruoyi.backend.entity.vo.DistEquitySummaryVO;
import com.ruoyi.backend.entity.vo.DistEquityTargetVO;
import com.ruoyi.backend.service.IDistEquityGrantService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.poi.ExcelUtil;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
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
    public Result<IPage<DistEquityGrant>> list(@RequestBody(required = false) DistEquityGrantPageDTO query) {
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
    public Result<DistEquityGrant> getInfo(@PathVariable Long id) {
        return Result.success(distEquityGrantService.getGrantInfo(id));
    }

    @Log(title = "股权期权管理", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:equity:add')")
    @PostMapping
    public Result<Void> add(@RequestBody DistEquityGrantSaveDTO dto) {
        distEquityGrantService.addGrant(dto);
        return Result.success();
    }

    @Log(title = "股权期权管理", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:equity:edit')")
    @PutMapping
    public Result<Void> edit(@RequestBody DistEquityGrantSaveDTO dto) {
        distEquityGrantService.editGrant(dto);
        return Result.success();
    }

    @Log(title = "股权期权管理", businessType = BusinessType.DELETE)
    @PreAuthorize("@ss.hasPermi('dist:equity:remove')")
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        distEquityGrantService.removeGrant(ids);
        return Result.success();
    }

    @Log(title = "股权期权管理", businessType = BusinessType.EXPORT)
    @PreAuthorize("@ss.hasPermi('dist:equity:export')")
    @PostMapping("/export")
    public void export(HttpServletResponse response, DistEquityGrantPageDTO query) {
        List<DistEquityGrant> list = distEquityGrantService.listByQuery(query == null ? new DistEquityGrantPageDTO() : query);
        List<DistEquityGrantExportVO> exportList = list.stream().map(this::buildExportVO).toList();
        ExcelUtil<DistEquityGrantExportVO> util = new ExcelUtil<>(DistEquityGrantExportVO.class);
        util.exportExcel(response, exportList, "股权期权台账");
    }

    private DistEquityGrantExportVO buildExportVO(DistEquityGrant grant) {
        DistEquityGrantExportVO vo = new DistEquityGrantExportVO();
        vo.setGrantNo(grant.getGrantNo());
        vo.setBatchNo(grant.getBatchNo());
        vo.setGrantSubject(grant.getGrantSubject());
        vo.setGrantedBy(grant.getGrantedBy());
        vo.setTargetName(grant.getTargetName());
        vo.setTargetUsername(grant.getTargetUsername());
        vo.setTargetPhone(grant.getTargetPhone());
        vo.setTargetLevelText(resolveLevelText(grant.getTargetLevel()));
        vo.setRegionText(buildRegionText(grant));
        vo.setStoreName(grant.getStoreName());
        vo.setEquityAmount(grant.getEquityAmount());
        vo.setOptionAmount(grant.getOptionAmount());
        vo.setShareQuantity(grant.getShareQuantity());
        vo.setEffectiveDate(grant.getEffectiveDate());
        vo.setLockMonths(grant.getLockMonths());
        vo.setUnlockDate(grant.getUnlockDate());
        vo.setPayoutCondition(grant.getPayoutCondition());
        vo.setGrantStatusText(resolveGrantStatusText(grant.getGrantStatus()));
        vo.setSupplementaryRemark(grant.getSupplementaryRemark());
        vo.setRemark(grant.getRemark());
        vo.setCreateTime(grant.getCreateTime());
        return vo;
    }

    private String buildRegionText(DistEquityGrant grant) {
        StringBuilder builder = new StringBuilder();
        appendRegion(builder, grant.getProvinceName());
        appendRegion(builder, grant.getCityName());
        appendRegion(builder, grant.getDistrictName());
        return builder.length() == 0 ? "-" : builder.toString();
    }

    private void appendRegion(StringBuilder builder, String value) {
        if (value == null || value.trim().isEmpty()) {
            return;
        }
        if (builder.length() > 0) {
            builder.append("/");
        }
        builder.append(value.trim());
    }

    private String resolveLevelText(Integer level) {
        if (level == null) {
            return "-";
        }
        return switch (level) {
            case 2 -> "门店";
            case 3 -> "区县代";
            case 4 -> "市代";
            case 5 -> "省代";
            case 6 -> "总部";
            default -> "未知";
        };
    }

    private String resolveGrantStatusText(String status) {
        if ("pending_effective".equals(status)) {
            return "待生效";
        }
        if ("locked".equals(status)) {
            return "锁定中";
        }
        if ("active".equals(status)) {
            return "已生效";
        }
        return status == null ? "-" : status;
    }
}
