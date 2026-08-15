package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistAppConfig;
import com.ruoyi.backend.entity.domain.DistAppVersion;
import com.ruoyi.backend.entity.dto.AppConfigSaveDTO;
import com.ruoyi.backend.entity.dto.AppFeedbackHandleDTO;
import com.ruoyi.backend.entity.dto.AppVersionSaveDTO;
import com.ruoyi.backend.entity.vo.AppFeedbackVO;
import com.ruoyi.backend.entity.vo.AppPackageUploadVO;
import com.ruoyi.backend.service.AppOperationsService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** 若依后台 App 关于信息、版本发布与意见反馈管理。 */
@RestController
@RequestMapping("/dist-app-operations")
@RequiredArgsConstructor
public class DistAppOperationsController {
    private final AppOperationsService service;

    @PreAuthorize("@ss.hasPermi('dist:appOperations:query')")
    @GetMapping("/config")
    public Result<DistAppConfig> getConfig() { return Result.success(service.getConfig()); }

    @PreAuthorize("@ss.hasPermi('dist:appOperations:edit')")
    @Log(title = "App关于信息", businessType = BusinessType.UPDATE)
    @PutMapping("/config")
    public Result<DistAppConfig> saveConfig(@Valid @RequestBody AppConfigSaveDTO dto) { return Result.success(service.saveConfig(dto)); }

    @PreAuthorize("@ss.hasPermi('dist:appOperations:list')")
    @GetMapping("/versions")
    public Result<IPage<DistAppVersion>> versions(@RequestParam(defaultValue = "1") Integer pageNum,
                                                  @RequestParam(defaultValue = "20") Integer pageSize,
                                                  @RequestParam(required = false) String platform,
                                                  @RequestParam(required = false) String status) {
        return Result.success(service.listVersions(pageNum, pageSize, platform, status));
    }

    @PreAuthorize("@ss.hasPermi('dist:appOperations:edit')")
    @Log(title = "App版本", businessType = BusinessType.UPDATE)
    @PostMapping("/versions")
    public Result<Void> saveVersion(@Valid @RequestBody AppVersionSaveDTO dto) { service.saveVersion(dto); return Result.success(); }

    @PreAuthorize("@ss.hasPermi('dist:appOperations:edit')")
    @PostMapping(value = "/versions/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<AppPackageUploadVO> uploadPackage(@RequestParam("file") MultipartFile file) { return Result.success(service.uploadAndroidPackage(file)); }

    @PreAuthorize("@ss.hasPermi('dist:appFeedback:list')")
    @GetMapping("/feedback")
    public Result<IPage<AppFeedbackVO>> feedback(@RequestParam(defaultValue = "1") Integer pageNum,
                                                 @RequestParam(defaultValue = "20") Integer pageSize,
                                                 @RequestParam(required = false) String status,
                                                 @RequestParam(required = false) String category,
                                                 @RequestParam(required = false) String keyword) {
        return Result.success(service.listFeedback(pageNum, pageSize, status, category, keyword));
    }

    @PreAuthorize("@ss.hasPermi('dist:appFeedback:query')")
    @GetMapping("/feedback/{id}")
    public Result<AppFeedbackVO> feedbackDetail(@PathVariable Long id) { return Result.success(service.getFeedback(id)); }

    @PreAuthorize("@ss.hasPermi('dist:appFeedback:handle')")
    @Log(title = "App意见反馈", businessType = BusinessType.UPDATE)
    @PutMapping("/feedback/{id}/handle")
    public Result<Void> handleFeedback(@PathVariable Long id, @Valid @RequestBody AppFeedbackHandleDTO dto) {
        service.handleFeedback(id, dto); return Result.success();
    }
}
