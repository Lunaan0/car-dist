package com.ruoyi.server.controller.backend;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.dto.ContractManageQueryDTO;
import com.ruoyi.server.entity.dto.ContractBusinessAssociationDTO;
import com.ruoyi.server.entity.dto.RegionPromotionContractRebuildDTO;
import com.ruoyi.server.entity.dto.QizongHistoryImportDTO;
import com.ruoyi.server.entity.vo.ContractManageDetailVO;
import com.ruoyi.server.entity.vo.ContractManageExportVO;
import com.ruoyi.server.entity.vo.ContractManageSummaryVO;
import com.ruoyi.server.entity.vo.ContractManageVO;
import com.ruoyi.server.entity.vo.RegionPromotionContractRebuildVO;
import com.ruoyi.server.entity.vo.QizongHistoryPreviewVO;
import com.ruoyi.server.service.ContractManagementService;
import com.ruoyi.server.service.IDistContractSignRecordService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.poi.ExcelUtil;
import com.ruoyi.common.utils.SecurityUtils;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestBody;
import jakarta.validation.Valid;

import java.util.List;
import java.util.Map;

/** 后台统一合同中心，仅提供审计、归档和文件访问，不允许修改合同正文或签署事实。 */
@RestController
@RequestMapping("/dist-contract")
@RequiredArgsConstructor
public class DistContractController {
    private final ContractManagementService contractManagementService;
    private final IDistContractSignRecordService contractSignRecordService;
    @PreAuthorize("@ss.hasPermi('dist:contract:list')")
    @GetMapping("/summary")
    public Result<ContractManageSummaryVO> summary(ContractManageQueryDTO query) {
        return Result.success(contractManagementService.summary(query));
    }

    @PreAuthorize("@ss.hasPermi('dist:contract:list')")
    @GetMapping("/list")
    public Result<IPage<ContractManageVO>> list(ContractManageQueryDTO query) {
        return Result.success(contractManagementService.listPage(query));
    }

    @PreAuthorize("@ss.hasPermi('dist:contract:query')")
    @GetMapping("/{recordId}")
    public Result<ContractManageDetailVO> detail(@PathVariable Long recordId) {
        return Result.success(contractManagementService.detail(recordId));
    }

    @Log(title = "查询企宗合同签署状态", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:contract:sync')")
    @PostMapping("/{recordId}/qizong-status/refresh")
    public Result<ContractManageDetailVO> refreshQizongStatus(@PathVariable Long recordId) {
        contractSignRecordService.refreshQizongSignatureProgress(recordId);
        return Result.success(contractManagementService.detail(recordId));
    }

    @PreAuthorize("@ss.hasPermi('dist:contract:import')")
    @GetMapping("/qizong-history/preview")
    public Result<QizongHistoryPreviewVO> previewQizongHistory(
            @RequestParam String flowId, @RequestParam com.ruoyi.server.enums.ContractType contractType,
            @RequestParam Long companyId) {
        return Result.success(contractSignRecordService.previewContractHistory(flowId, contractType, companyId));
    }

    @Log(title = "补录企宗历史合同", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:contract:import')")
    @PostMapping("/qizong-history/import")
    public Result<ContractManageDetailVO> importQizongHistory(@Valid @RequestBody QizongHistoryImportDTO dto) {
        Long recordId = contractSignRecordService.importContractHistory(
            dto.getFlowId(), dto.getContractType(), dto.getCompanyId(), SecurityUtils.getUserId());
        return Result.success(contractManagementService.detail(recordId));
    }

    @Log(title = "补充历史合同业务关联", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:contract:import')")
    @PutMapping("/{recordId}/business-association")
    public Result<ContractManageDetailVO> completeHistoryBusinessAssociation(
            @PathVariable Long recordId, @Valid @RequestBody ContractBusinessAssociationDTO dto) {
        contractSignRecordService.completeHistoryBusinessAssociation(
            recordId, dto.getBizType(), dto.getBizId(), SecurityUtils.getUserId());
        return Result.success(contractManagementService.detail(recordId));
    }

    @PreAuthorize("@ss.hasPermi('dist:contract:preview')")
    @GetMapping("/{recordId}/preview-url")
    public Result<String> previewUrl(@PathVariable Long recordId) {
        return Result.success(contractManagementService.previewUrl(recordId));
    }

    @PreAuthorize("@ss.hasPermi('dist:contract:download')")
    @GetMapping("/{recordId}/download-url")
    public Result<String> downloadUrl(@PathVariable Long recordId) {
        return Result.success(contractManagementService.downloadUrl(recordId));
    }

    @Log(title = "合同归档重试", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:contract:archive')")
    @PostMapping("/{recordId}/archive/retry")
    public Result<Void> retryArchive(@PathVariable Long recordId) {
        contractManagementService.retryArchive(recordId);
        return Result.success();
    }

    @Log(title = "撤销电子签合同", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:contract:cancel')")
    @PostMapping("/{recordId}/cancel")
    public Result<Void> cancel(@PathVariable Long recordId) {
        contractManagementService.cancelPendingContract(recordId);
        return Result.success();
    }

    @Log(title = "重建区域经营协议", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:contract:rebuild')")
    @PostMapping("/{recordId}/region-promotion/rebuild")
    public Result<RegionPromotionContractRebuildVO> rebuildRegionPromotionContract(
            @PathVariable Long recordId,
            @Valid @RequestBody RegionPromotionContractRebuildDTO dto) {
        return Result.success(contractSignRecordService.rebuildRegionPromotionContract(
            recordId, SecurityUtils.getUserId(), dto.getReason()));
    }

    @Log(title = "合同台账", businessType = BusinessType.EXPORT)
    @PreAuthorize("@ss.hasPermi('dist:contract:export')")
    @PostMapping("/export")
    public void export(HttpServletResponse response, ContractManageQueryDTO query) {
        List<ContractManageExportVO> data = contractManagementService.listExportData(query);
        new ExcelUtil<>(ContractManageExportVO.class).exportExcel(response, data, "合同台账");
    }

    @PreAuthorize("@ss.hasPermi('dist:contract:list')")
    @GetMapping("/provider-readiness")
    public Result<Map<String, Object>> providerReadiness() {
        return Result.success(contractManagementService.providerReadiness());
    }

    @PreAuthorize("@ss.hasPermi('dist:contract:resource')")
    @GetMapping("/electronic-sign/resources")
    public Result<Map<String, Object>> electronicSignResources() {
        return Result.success(contractManagementService.electronicSignResources());
    }

    /**
     * 后台按企业主体查询企宗电子签模板角色，用返回的角色键保存公司×模板映射。
     * 该接口不会向浏览器返回企宗密钥或企业签署人敏感信息。
     */
    @PreAuthorize("@ss.hasPermi('dist:contractFlowConfig:query')")
    @GetMapping("/electronic-sign/template-roles")
    public Result<Map<String, Object>> electronicSignTemplateRoles(@RequestParam Long companyId,
                                                                    @RequestParam String templateId) {
        return Result.success(contractManagementService.electronicSignTemplateRoles(companyId, templateId));
    }
}
