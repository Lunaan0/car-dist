package com.ruoyi.server.controller.backend;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.dto.InsuranceClaimSaveDTO;
import com.ruoyi.server.entity.dto.InsuranceCoverageItemSaveDTO;
import com.ruoyi.server.entity.dto.InsuranceFollowupSaveDTO;
import com.ruoyi.server.entity.dto.InsuranceMaterialSaveDTO;
import com.ruoyi.server.entity.dto.InsurancePolicySaveDTO;
import com.ruoyi.server.entity.dto.InsuranceProductSaveDTO;
import com.ruoyi.server.entity.dto.InsuranceProductStatusUpdateDTO;
import com.ruoyi.server.entity.vo.InsurancePolicyVO;
import com.ruoyi.server.entity.vo.InsuranceDashboardVO;
import com.ruoyi.server.entity.vo.InsuranceProductVO;
import com.ruoyi.server.entity.vo.InsuranceCoverageItemVO;
import com.ruoyi.server.entity.vo.InsuranceClaimVO;
import com.ruoyi.server.entity.vo.InsurancePolicyOrderOptionVO;
import com.ruoyi.server.service.ICarInsuranceService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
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

import java.util.Map;
import java.util.List;

/** 保险方案、保单、续保和理赔的后台管理接口。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/dist-insurance")
public class DistInsuranceController {

    private final ICarInsuranceService service;

    private final ObjectStorageService objectStorageService;

    @PreAuthorize("@ss.hasPermi('dist:insurance:list')")
    @GetMapping("/product/list")
    public Result<IPage<InsuranceProductVO>> products(Integer pageNum, Integer pageSize, String keyword, String status) {
        return Result.success(service.listProducts(pageNum, pageSize, keyword, status));
    }

    /** 新建保单使用的产品选项不分页，且只允许选择当前启用的产品。 */
    @PreAuthorize("@ss.hasPermi('dist:insurance:add')")
    @GetMapping("/product-options")
    public Result<List<InsuranceProductVO>> productOptions() {
        return Result.success(service.listEnabledProductsForApp());
    }

    @PreAuthorize("@ss.hasPermi('dist:insurance:list')")
    @GetMapping("/coverage-item/list")
    public Result<IPage<InsuranceCoverageItemVO>> coverageItems(Integer pageNum, Integer pageSize, String keyword,
                                                                   String status) {
        return Result.success(service.listCoverageItems(pageNum, pageSize, keyword, status));
    }

    @PreAuthorize("@ss.hasPermi('dist:insurance:add')")
    @PostMapping("/coverage-item")
    public Result<Long> saveCoverageItem(@Valid @RequestBody InsuranceCoverageItemSaveDTO dto) {
        return Result.success(service.saveCoverageItem(dto));
    }

    // 删除会影响历史方案可选范围，只开放给保险主管；专员只能新增和维护在用资料。
    @PreAuthorize("@ss.hasPermi('dist:insurance:remove')")
    @DeleteMapping("/coverage-item/{id}")
    public Result<Void> deleteCoverageItem(@PathVariable Long id) {
        service.deleteCoverageItem(id);
        return Result.success();
    }

    @Log(title = "保险方案", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:insurance:add')")
    @PostMapping("/product")
    public Result<Long> saveProduct(@Valid @RequestBody InsuranceProductSaveDTO dto) {
        return Result.success(service.saveProduct(dto));
    }

    @Log(title = "保险产品状态", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:insurance:edit')")
    @PostMapping("/product/{id}/status")
    public Result<Void> updateProductStatus(@PathVariable Long id,
                                            @Valid @RequestBody InsuranceProductStatusUpdateDTO dto) {
        service.updateProductStatus(id, dto.getStatus());
        return Result.success();
    }

    @Log(title = "保险方案", businessType = BusinessType.DELETE)
    @PreAuthorize("@ss.hasPermi('dist:insurance:remove')")
    @DeleteMapping("/product/{id}")
    public Result<Void> deleteProduct(@PathVariable Long id) {
        service.deleteProduct(id);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:insurance:list')")
    @GetMapping("/policy/list")
    public Result<IPage<InsurancePolicyVO>> policies(Integer pageNum, Integer pageSize, String keyword,
                                                       String status, String orderNo, String expiryBefore) {
        return Result.success(service.listPolicies(pageNum, pageSize, keyword, status, orderNo, expiryBefore));
    }

    @PreAuthorize("@ss.hasPermi('dist:insurance:query')")
    @GetMapping("/policy/{id}")
    public Result<InsurancePolicyVO> policy(@PathVariable Long id) {
        return Result.success(service.getPolicy(id));
    }

    @Log(title = "汽车订单保险草稿", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:insurance:add')")
    @PostMapping("/policy/order/{orderId}/ensure-draft")
    public Result<Long> ensurePolicyDraftForOrder(@PathVariable Long orderId) {
        return Result.success(service.ensureInitialDraftForOrder(orderId));
    }

    @PreAuthorize("@ss.hasPermi('dist:insurance:add')")
    @GetMapping("/policy-order-options")
    public Result<List<InsurancePolicyOrderOptionVO>> policyOrderOptions() {
        return Result.success(service.listPolicyOrderOptions());
    }

    @Log(title = "保险保单", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:insurance:add')")
    @PostMapping("/policy")
    public Result<Long> savePolicy(@Valid @RequestBody InsurancePolicySaveDTO dto) {
        return Result.success(service.savePolicy(dto));
    }

    @Log(title = "保险保单收款确认", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:insurance:add')")
    @PostMapping("/policy/{id}/confirm-payment")
    public Result<Void> confirmPayment(@PathVariable Long id) {
        service.confirmPayment(id);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:insurance:list')")
    @GetMapping("/dashboard")
    public Result<InsuranceDashboardVO> dashboard() {
        return Result.success(service.dashboard());
    }

    @PreAuthorize("@ss.hasPermi('dist:insurance:list')")
    @GetMapping("/renewal-task/list")
    public Result<IPage<InsurancePolicyVO>> renewalTasks(Integer pageNum, Integer pageSize,
                                                           @RequestParam(required = false) Integer days) {
        return Result.success(service.listRenewalTasks(pageNum, pageSize, days));
    }

    @PreAuthorize("@ss.hasPermi('dist:insurance:list')")
    @GetMapping("/claim/list")
    public Result<IPage<InsuranceClaimVO>> claims(Integer pageNum, Integer pageSize, String status) {
        return Result.success(service.listClaims(pageNum, pageSize, status));
    }

    @Log(title = "保险资料归档", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:insurance:add')")
    @PostMapping("/material")
    public Result<Void> material(@Valid @RequestBody InsuranceMaterialSaveDTO dto) {
        service.addMaterial(dto);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:insurance:add')")
    @PostMapping(value = "/material/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<Map<String, String>> uploadMaterial(@RequestParam("policyId") Long policyId,
                                                      @RequestParam("file") MultipartFile file) {
        // 资料对象路径中固定包含保单 ID，归档时再次校验同一前缀，防止跨保单复用已知对象键。
        service.getPolicy(policyId);
        ObjectStorageUploadVo upload = objectStorageService.upload(file, "insurance/material/" + policyId,
            ObjectStorageAccessPolicy.PRIVATE);
        String fileName = file.getOriginalFilename() == null ? upload.getObjectKey() : file.getOriginalFilename();
        return Result.success(Map.of("objectKey", upload.getObjectKey(), "fileName", fileName));
    }

    @Log(title = "续保跟进", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:insurance:add')")
    @PostMapping("/followup")
    public Result<Void> followup(@Valid @RequestBody InsuranceFollowupSaveDTO dto) {
        service.addFollowup(dto);
        return Result.success();
    }

    @Log(title = "保险出险", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:insurance:add')")
    @PostMapping("/claim")
    public Result<Void> claim(@Valid @RequestBody InsuranceClaimSaveDTO dto) {
        service.addClaim(dto);
        return Result.success();
    }

    /**
     * 更新理赔案件当前处理状态、金额及说明；案件所属保单由服务层固定校验，不允许跨保单调整。
     */
    @Log(title = "理赔案件处理", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:insurance:edit')")
    @PutMapping("/claim/{id}")
    public Result<Void> updateClaim(@PathVariable Long id, @Valid @RequestBody InsuranceClaimSaveDTO dto) {
        service.updateClaim(id, dto);
        return Result.success();
    }
}
