package com.ruoyi.server.controller.backend.home;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.dto.DistHomeContentSaveDTO;
import com.ruoyi.server.entity.vo.DistHomeContentVO;
import com.ruoyi.server.service.IDistHomeContentService;
import com.ruoyi.server.service.HomeFixedImageService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;

/** 分销后台车主首页运营内容管理。 */
@RestController
@RequestMapping("/dist-home-content")
@RequiredArgsConstructor
public class DistHomeContentController {

    private final IDistHomeContentService homeContentService;
    private final HomeFixedImageService fixedImageService;

    @PreAuthorize("@ss.hasPermi('dist:homeContent:list')")
    @GetMapping("/fixed-images")
    public Result<Map<String, String>> fixedImages() {
        return Result.success(fixedImageService.listUrls());
    }

    @PreAuthorize("@ss.hasPermi('dist:homeContent:edit')")
    @PutMapping("/fixed-images/{slot}")
    public Result<Void> saveFixedImage(@PathVariable String slot, @RequestBody Map<String, String> body) {
        fixedImageService.save(slot, body.get("objectKey"));
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:homeContent:list')")
    @GetMapping("/list")
    public Result<IPage<DistHomeContentVO>> list(@RequestParam(defaultValue = "1") Integer pageNum,
                                               @RequestParam(defaultValue = "10") Integer pageSize,
                                               @RequestParam(required = false) String title,
                                               @RequestParam(required = false) String contentType,
                                               @RequestParam(required = false) String status) {
        return Result.success(homeContentService.listPage(pageNum, pageSize, title, contentType, status));
    }

    @PreAuthorize("@ss.hasPermi('dist:homeContent:query')")
    @GetMapping("/{id}")
    public Result<DistHomeContentVO> getInfo(@PathVariable Long id) {
        return Result.success(homeContentService.getContentDetail(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:homeContent:add')")
    @Log(title = "车主首页内容", businessType = BusinessType.INSERT)
    @PostMapping
    public Result<Void> add(@Valid @RequestBody DistHomeContentSaveDTO saveDTO) {
        saveDTO.setId(null);
        homeContentService.addContent(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:homeContent:edit')")
    @Log(title = "车主首页内容", businessType = BusinessType.UPDATE)
    @PutMapping
    public Result<Void> edit(@Valid @RequestBody DistHomeContentSaveDTO saveDTO) {
        homeContentService.updateContent(saveDTO);
        return Result.success();
    }

    /**
     * 首页内容文件统一保存至 OSS，表中仅保存返回的对象键。
     * 视频和手册不落在应用服务器磁盘，避免发布、扩容或清理临时文件时破坏已发布内容。
     */
    @PreAuthorize("@ss.hasAnyPermi('dist:homeContent:add,dist:homeContent:edit')")
    @Log(title = "车主首页内容", businessType = BusinessType.INSERT)
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<ObjectStorageUploadVo> upload(@RequestParam("file") MultipartFile file,
                                                 @RequestParam("fileType") String fileType) {
        return Result.success(homeContentService.uploadContentMedia(file, fileType));
    }

    @PreAuthorize("@ss.hasPermi('dist:homeContent:remove')")
    @Log(title = "车主首页内容", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        homeContentService.removeContents(ids);
        return Result.success();
    }
}
