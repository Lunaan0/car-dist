package com.ruoyi.server.controller.backend;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.domain.DistContractTemplate;
import com.ruoyi.server.entity.domain.DistContractTemplateFixedValue;
import com.ruoyi.server.entity.domain.DistContractTemplateDateRule;
import com.ruoyi.server.entity.dto.DistCompanySaveDTO;
import com.ruoyi.server.entity.dto.DistContractTemplateSaveDTO;
import com.ruoyi.server.entity.dto.DistContractTemplateFixedValueSaveDTO;
import com.ruoyi.server.entity.dto.DistContractTemplateDateRuleSaveDTO;
import com.ruoyi.server.entity.vo.DistCompanyManageVO;
import com.ruoyi.server.entity.vo.DistCompanyOptionVO;
import com.ruoyi.server.entity.vo.DistCompanyTemplateValidationVO;
import com.ruoyi.server.entity.vo.DistContractTemplateFieldSourceVO;
import com.ruoyi.server.service.IDistCompanyService;
import com.ruoyi.server.service.ContractTemplateDateRuleService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.service.ObjectStorageService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** 分公司主体、企宗电子签企业身份、印章和合同模板维护接口。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/dist-company")
public class DistCompanyController {

    private final IDistCompanyService companyService;
    private final ContractTemplateDateRuleService dateRuleService;
    private final ObjectStorageService objectStorageService;

    @PreAuthorize("@ss.hasPermi('dist:company:list')")
    @GetMapping("/list")
    public Result<IPage<DistCompanyManageVO>> list(Integer pageNum, Integer pageSize,
                                                    String keyword, String companyType, String status) {
        return Result.success(companyService.listPage(pageNum, pageSize, keyword, companyType, status));
    }

    @PreAuthorize("@ss.hasPermi('dist:company:query')")
    @GetMapping("/options")
    public Result<List<DistCompanyOptionVO>> options(@RequestParam(required = false) String companyType) {
        return Result.success(companyService.listOptions(companyType));
    }

    @PreAuthorize("@ss.hasPermi('dist:company:query')")
    @GetMapping("/{companyId}/qizong-templates")
    public Result<java.util.Map<String, Object>> qizongTemplates(@PathVariable Long companyId,
            @RequestParam(required = false) String templateId,
            @RequestParam(required = false) Integer offset,
            @RequestParam(required = false) Integer limit) {
        return Result.success(companyService.describeQizongRemoteTemplates(companyId, templateId, offset, limit));
    }

    @PreAuthorize("@ss.hasPermi('dist:company:query')")
    @GetMapping("/{id}")
    public Result<DistCompanyManageVO> getInfo(@PathVariable Long id) {
        return Result.success(companyService.getManageInfo(id));
    }

    @Log(title = "分公司主体维护", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:company:add')")
    @PostMapping
    public Result<Long> add(@Valid @RequestBody DistCompanySaveDTO dto) {
        return Result.success(companyService.saveCompany(dto));
    }

    @Log(title = "分公司主体维护", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:company:edit')")
    @PutMapping
    public Result<Long> edit(@Valid @RequestBody DistCompanySaveDTO dto) {
        return Result.success(companyService.saveCompany(dto));
    }

    @Log(title = "分公司主体维护", businessType = BusinessType.DELETE)
    @PreAuthorize("@ss.hasPermi('dist:company:remove')")
    @DeleteMapping("/{id}")
    public Result<Void> remove(@PathVariable Long id) {
        companyService.removeCompany(id);
        return Result.success();
    }

    @Log(title = "分公司证照和电子公章", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:company:edit')")
    @PostMapping(value = "/{id}/file/{fileType}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<ObjectStorageUploadVo> uploadFile(@PathVariable Long id, @PathVariable String fileType,
                                                    @RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ServiceException("上传文件不能为空");
        }
        ObjectStorageUploadVo upload = objectStorageService.upload(
            file, "company/" + id + "/" + fileType, ObjectStorageAccessPolicy.PRIVATE);
        companyService.attachFile(id, fileType, upload);
        return Result.success(upload);
    }

    @Log(title = "企宗电子签主体联机校验", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:company:edit')")
    @PostMapping("/{id}/qizong-verify")
    public Result<Void> verifyQizongConfiguration(@PathVariable Long id) {
        companyService.verifyQizongConfiguration(id);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:company:list')")
    @GetMapping("/{id}/qizong-validations")
    public Result<List<DistCompanyTemplateValidationVO>> qizongValidations(@PathVariable Long id) {
        return Result.success(companyService.listQizongTemplateValidations(id));
    }

    @Log(title = "企宗电子签合同模板联机校验", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:company:edit')")
    @PostMapping("/{id}/qizong-verify/template/{templateId}")
    public Result<DistCompanyTemplateValidationVO> verifyQizongTemplate(@PathVariable Long id,
                                                                         @PathVariable Long templateId) {
        return Result.success(companyService.verifyQizongTemplate(id, templateId));
    }

    @PreAuthorize("@ss.hasPermi('dist:company:list')")
    @GetMapping("/template/list")
    public Result<List<DistContractTemplate>> templates(String providerCode, String enabled) {
        return Result.success(companyService.listTemplates(providerCode, enabled));
    }

    @PreAuthorize("@ss.hasPermi('dist:company:list')")
    @GetMapping("/template/{id}/field-sources")
    public Result<List<DistContractTemplateFieldSourceVO>> templateFieldSources(@PathVariable Long id) {
        return Result.success(companyService.listTemplateFieldSources(id));
    }

    @Log(title = "电子合同模板维护", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:company:edit')")
    @PutMapping("/template")
    public Result<Long> saveTemplate(@Valid @RequestBody DistContractTemplateSaveDTO dto) {
        return Result.success(companyService.saveTemplate(dto));
    }

    @Log(title = "电子合同模板维护", businessType = BusinessType.DELETE)
    @PreAuthorize("@ss.hasPermi('dist:company:remove')")
    @DeleteMapping("/template/{id}")
    public Result<Void> removeTemplate(@PathVariable Long id) {
        companyService.removeTemplate(id);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:company:list')")
    @GetMapping("/template-fixed-values/list")
    public Result<List<DistContractTemplateFixedValue>> templateFixedValues(
            @RequestParam(required = false) String templateKey) {
        return Result.success(companyService.listTemplateFixedValues(templateKey));
    }

    @Log(title = "合同模板固定值维护", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:company:edit')")
    @PostMapping("/template-fixed-values")
    public Result<Long> addTemplateFixedValue(@Valid @RequestBody DistContractTemplateFixedValueSaveDTO dto) {
        return Result.success(companyService.saveTemplateFixedValue(dto));
    }

    @Log(title = "合同模板固定值维护", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:company:edit')")
    @PutMapping("/template-fixed-values")
    public Result<Long> editTemplateFixedValue(@Valid @RequestBody DistContractTemplateFixedValueSaveDTO dto) {
        return Result.success(companyService.saveTemplateFixedValue(dto));
    }

    @Log(title = "合同模板固定值维护", businessType = BusinessType.DELETE)
    @PreAuthorize("@ss.hasPermi('dist:company:remove')")
    @DeleteMapping("/template-fixed-values/{id}")
    public Result<Void> removeTemplateFixedValue(@PathVariable Long id) {
        companyService.removeTemplateFixedValue(id);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:company:list')")
    @GetMapping("/template-date-rules/list")
    public Result<List<DistContractTemplateDateRule>> templateDateRules(
            @RequestParam(required = false) String templateKey) {
        return Result.success(dateRuleService.list(templateKey));
    }

    @Log(title = "合同模板日期规则维护", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:company:edit')")
    @PostMapping("/template-date-rules")
    public Result<Long> addTemplateDateRule(@Valid @RequestBody DistContractTemplateDateRuleSaveDTO dto) {
        return Result.success(dateRuleService.save(dto));
    }

    @Log(title = "合同模板日期规则维护", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:company:edit')")
    @PutMapping("/template-date-rules")
    public Result<Long> editTemplateDateRule(@Valid @RequestBody DistContractTemplateDateRuleSaveDTO dto) {
        return Result.success(dateRuleService.save(dto));
    }

    @Log(title = "合同模板日期规则维护", businessType = BusinessType.DELETE)
    @PreAuthorize("@ss.hasPermi('dist:company:remove')")
    @DeleteMapping("/template-date-rules/{id}")
    public Result<Void> removeTemplateDateRule(@PathVariable Long id) {
        dateRuleService.remove(id);
        return Result.success();
    }
}
