package com.ruoyi.backend.controller.dist.learning;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.LearningCategorySaveDTO;
import com.ruoyi.backend.entity.dto.LearningContentSaveDTO;
import com.ruoyi.backend.entity.vo.LearningContentVO;
import com.ruoyi.backend.service.ILearningCenterService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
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

/** 后台车主学习中心内容运营接口。 */
@RestController
@RequestMapping("/dist-learning")
@RequiredArgsConstructor
public class DistLearningCenterController {

    private final ILearningCenterService learningCenterService;

    @PreAuthorize("@ss.hasPermi('dist:learningCategory:list')")
    @GetMapping("/categories")
    public Result<?> categories() {
        return Result.success(learningCenterService.listCategoriesForAdmin());
    }

    @PreAuthorize("@ss.hasPermi('dist:learningCategory:edit')")
    @Log(title = "车主学习分类", businessType = BusinessType.UPDATE)
    @PutMapping("/categories")
    public Result<Void> updateCategory(@Valid @RequestBody LearningCategorySaveDTO saveDTO) {
        learningCenterService.updateCategory(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:learningContent:list')")
    @GetMapping("/contents/list")
    public Result<IPage<LearningContentVO>> contents(
        @RequestParam(defaultValue = "1") Integer pageNum,
        @RequestParam(defaultValue = "10") Integer pageSize,
        @RequestParam(required = false) String categoryCode,
        @RequestParam(required = false) String title,
        @RequestParam(required = false) String contentType,
        @RequestParam(required = false) String publishStatus) {
        return Result.success(learningCenterService.listContentsForAdmin(
            pageNum, pageSize, categoryCode, title, contentType, publishStatus));
    }

    @PreAuthorize("@ss.hasPermi('dist:learningContent:query')")
    @GetMapping("/contents/{id}")
    public Result<LearningContentVO> content(@PathVariable Long id) {
        return Result.success(learningCenterService.getContentForAdmin(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:learningContent:add')")
    @Log(title = "车主学习内容", businessType = BusinessType.INSERT)
    @PostMapping("/contents")
    public Result<Long> addContent(@Valid @RequestBody LearningContentSaveDTO saveDTO) {
        saveDTO.setId(null);
        return Result.success(learningCenterService.addContent(saveDTO));
    }

    @PreAuthorize("@ss.hasPermi('dist:learningContent:edit')")
    @Log(title = "车主学习内容", businessType = BusinessType.UPDATE)
    @PutMapping("/contents")
    public Result<Void> updateContent(@Valid @RequestBody LearningContentSaveDTO saveDTO) {
        learningCenterService.updateContent(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:learningContent:remove')")
    @Log(title = "车主学习内容", businessType = BusinessType.DELETE)
    @DeleteMapping("/contents/{ids}")
    public Result<Void> removeContent(@PathVariable Long[] ids) {
        learningCenterService.removeContents(ids);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:learningContent:publish')")
    @Log(title = "车主学习内容发布", businessType = BusinessType.UPDATE)
    @PostMapping("/contents/{id}/publish")
    public Result<Void> publish(@PathVariable Long id) {
        learningCenterService.publishContent(id);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:learningContent:publish')")
    @Log(title = "车主学习内容下架", businessType = BusinessType.UPDATE)
    @PostMapping("/contents/{id}/offline")
    public Result<Void> offline(@PathVariable Long id) {
        learningCenterService.offlineContent(id);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:learningContent:add')")
    @Log(title = "车主政策新版本", businessType = BusinessType.INSERT)
    @PostMapping("/contents/{id}/copy-version")
    public Result<Long> copyVersion(@PathVariable Long id) {
        return Result.success(learningCenterService.copyPolicyVersion(id));
    }

    @PreAuthorize("@ss.hasAnyPermi('dist:learningContent:add,dist:learningContent:edit,dist:learningCategory:edit')")
    @Log(title = "车主学习内容文件", businessType = BusinessType.INSERT)
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<ObjectStorageUploadVo> upload(@RequestParam("file") MultipartFile file,
                                                @RequestParam("fileType") String fileType) {
        return Result.success(learningCenterService.uploadMedia(file, fileType));
    }
}

