package com.ruoyi.backend.controller.dist;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.CarInsuranceProduct;
import com.ruoyi.backend.entity.domain.CarInsuranceCoverageItem;
import com.ruoyi.backend.entity.dto.*;
import com.ruoyi.backend.entity.vo.InsurancePolicyVO;
import com.ruoyi.backend.service.ICarInsuranceService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.service.ObjectStorageService;
import java.util.Map;
/** 保险方案、保单、续保与出险的后台管理接口。 */
@RestController @RequiredArgsConstructor @RequestMapping("/dist-insurance")
public class DistInsuranceController {
 private final ICarInsuranceService service;
 private final ObjectStorageService objectStorageService;
 @PreAuthorize("@ss.hasPermi('dist:insurance:list')") @GetMapping("/product/list") public Result<IPage<CarInsuranceProduct>> products(Integer pageNum,Integer pageSize,String keyword,String status){return Result.success(service.listProducts(pageNum,pageSize,keyword,status));}
 @PreAuthorize("@ss.hasPermi('dist:insurance:list')") @GetMapping("/coverage-item/list") public Result<IPage<CarInsuranceCoverageItem>> coverageItems(Integer pageNum,Integer pageSize,String keyword,String status){return Result.success(service.listCoverageItems(pageNum,pageSize,keyword,status));}
 @Log(title="保险保障项目",businessType=BusinessType.INSERT) @PreAuthorize("@ss.hasPermi('dist:insurance:add')") @PostMapping("/coverage-item") public Result<Long> saveCoverageItem(@Valid @RequestBody InsuranceCoverageItemSaveDTO dto){return Result.success(service.saveCoverageItem(dto));}
 @Log(title="保险保障项目",businessType=BusinessType.DELETE) @PreAuthorize("@ss.hasPermi('dist:insurance:edit')") @DeleteMapping("/coverage-item/{id}") public Result<Void> deleteCoverageItem(@PathVariable Long id){service.deleteCoverageItem(id);return Result.success();}
 @Log(title="保险方案",businessType=BusinessType.INSERT) @PreAuthorize("@ss.hasPermi('dist:insurance:add')") @PostMapping("/product") public Result<Long> saveProduct(@Valid @RequestBody InsuranceProductSaveDTO dto){return Result.success(service.saveProduct(dto));}
 @Log(title="保险方案",businessType=BusinessType.DELETE) @PreAuthorize("@ss.hasPermi('dist:insurance:edit')") @DeleteMapping("/product/{id}") public Result<Void> deleteProduct(@PathVariable Long id){service.deleteProduct(id);return Result.success();}
 @PreAuthorize("@ss.hasPermi('dist:insurance:list')") @GetMapping("/policy/list") public Result<IPage<InsurancePolicyVO>> policies(Integer pageNum,Integer pageSize,String keyword,String status,String expiryBefore){return Result.success(service.listPolicies(pageNum,pageSize,keyword,status,expiryBefore));}
 @PreAuthorize("@ss.hasPermi('dist:insurance:query')") @GetMapping("/policy/{id}") public Result<InsurancePolicyVO> policy(@PathVariable Long id){return Result.success(service.getPolicy(id));}
 @Log(title="保险保单",businessType=BusinessType.INSERT) @PreAuthorize("@ss.hasPermi('dist:insurance:add')") @PostMapping("/policy") public Result<Long> savePolicy(@Valid @RequestBody InsurancePolicySaveDTO dto){return Result.success(service.savePolicy(dto));}
 @Log(title="保险资料归档",businessType=BusinessType.INSERT) @PreAuthorize("@ss.hasPermi('dist:insurance:add')") @PostMapping("/material") public Result<Void> material(@Valid @RequestBody InsuranceMaterialSaveDTO dto){service.addMaterial(dto);return Result.success();}
 @PreAuthorize("@ss.hasPermi('dist:insurance:add')") @PostMapping(value="/material/upload", consumes=MediaType.MULTIPART_FORM_DATA_VALUE) public Result<Map<String,String>> uploadMaterial(@RequestParam("file") MultipartFile file) {
  ObjectStorageUploadVo upload = objectStorageService.upload(file,"insurance/material",ObjectStorageAccessPolicy.PRIVATE);
  return Result.success(Map.of("objectKey",upload.getObjectKey(),"fileName",file.getOriginalFilename() == null ? upload.getObjectKey() : file.getOriginalFilename()));
 }
 @Log(title="续保跟进",businessType=BusinessType.INSERT) @PreAuthorize("@ss.hasPermi('dist:insurance:add')") @PostMapping("/followup") public Result<Void> followup(@Valid @RequestBody InsuranceFollowupSaveDTO dto){service.addFollowup(dto);return Result.success();}
 @Log(title="保险出险",businessType=BusinessType.INSERT) @PreAuthorize("@ss.hasPermi('dist:insurance:add')") @PostMapping("/claim") public Result<Void> claim(@Valid @RequestBody InsuranceClaimSaveDTO dto){service.addClaim(dto);return Result.success();}
}
