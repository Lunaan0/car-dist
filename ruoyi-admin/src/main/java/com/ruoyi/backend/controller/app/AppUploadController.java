package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.utils.AppSecurityUtils;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.service.ObjectStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "AppUpload", description = "App 通用上传接口")
@RestController
@RequiredArgsConstructor
@RequestMapping("/app")
public class AppUploadController {

    private static final Logger log = LoggerFactory.getLogger(AppUploadController.class);

    private final ObjectStorageService objectStorageService;

    @Operation(summary = "上传文件", description = "App 通用文件上传接口，使用 multipart/form-data 上传 file 字段。")
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AjaxResult uploadFile(
            @Parameter(description = "上传文件，表单字段名为 file", required = true)
            @RequestParam("file") MultipartFile file) {
        try {
            AppSecurityUtils.getRequiredDistUserId();
            ObjectStorageUploadVo result = objectStorageService.upload(
                    file, "app/common", ObjectStorageAccessPolicy.PUBLIC);
            AjaxResult ajax = AjaxResult.success();
            ajax.put("url", result.getAccessUrl());
            // 保持原字段名，fileName 改为可直接持久化和访问的对象完整地址。
            ajax.put("fileName", result.getAccessUrl());
            ajax.put("newFileName", result.getObjectKey().substring(result.getObjectKey().lastIndexOf('/') + 1));
            ajax.put("originalFilename", file.getOriginalFilename());
            ajax.put("bucket", result.getBucket());
            ajax.put("objectKey", result.getObjectKey());
            return ajax;
        } catch (Exception exception) {
            log.error("App 文件上传失败", exception);
            return AjaxResult.error(exception.getMessage());
        }
    }
}
