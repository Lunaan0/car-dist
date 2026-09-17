package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.ContractManageQueryDTO;
import com.ruoyi.backend.entity.dto.TencentEssTestContractCreateDTO;
import com.ruoyi.backend.entity.vo.ContractManageDetailVO;
import com.ruoyi.backend.entity.vo.ContractManageExportVO;
import com.ruoyi.backend.entity.vo.ContractManageSummaryVO;
import com.ruoyi.backend.entity.vo.ContractManageVO;
import com.ruoyi.backend.entity.vo.ElectronicContractLaunchVO;
import com.ruoyi.backend.service.ContractManagementService;
import com.ruoyi.backend.service.TencentEssTestContractService;
import com.ruoyi.common.annotation.Anonymous;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.poi.ExcelUtil;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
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
    private final TencentEssTestContractService tencentEssTestContractService;

    @Log(title = "创建腾讯测试合同", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:contract:testElectronicSign')")
    @PostMapping("/test/tencent-ess/region-operation")
    public Result<ContractManageDetailVO> createTencentEssTestContract(
            @Valid @RequestBody TencentEssTestContractCreateDTO dto) {
        return Result.success(tencentEssTestContractService.create(dto));
    }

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

    @Log(title = "生成合同签署链接", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:contract:signUrl')")
    @PostMapping("/{recordId}/participants/{participantId}/sign-url")
    public Result<ElectronicContractLaunchVO> createParticipantSignUrl(@PathVariable Long recordId,
                                                                        @PathVariable Long participantId) {
        return Result.success(contractManagementService.createParticipantSignUrl(recordId, participantId));
    }

    @Log(title = "撤销电子签合同", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:contract:cancel')")
    @PostMapping("/{recordId}/cancel")
    public Result<Void> cancel(@PathVariable Long recordId) {
        contractManagementService.cancelPendingContract(recordId);
        return Result.success();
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
    @GetMapping("/tencent-ess/resources")
    public Result<Map<String, Object>> tencentEssResources() {
        return Result.success(contractManagementService.tencentEssResources());
    }

    /**
     * 后台按企业主体查询腾讯电子签模板角色，用返回的 RecipientId 保存公司×模板映射。
     * 该接口不会向浏览器返回腾讯云凭证或企业签署人敏感信息。
     */
    @Anonymous
    @GetMapping("/tencent-ess/template-recipients")
    public Result<Map<String, Object>> tencentEssTemplateRecipients(@RequestParam Long companyId,
                                                                      @RequestParam String templateId) {
        return Result.success(contractManagementService.tencentEssTemplateRecipients(companyId, templateId));
    }
}
