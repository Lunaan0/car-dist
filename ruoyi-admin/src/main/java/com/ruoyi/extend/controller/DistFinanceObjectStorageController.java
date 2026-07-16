package com.ruoyi.extend.controller;

import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.service.ObjectStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 金融资料仅允许存入私有目录，通过金融权限按需生成短时访问地址。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/oss/storage/finance-material")
@Tag(name = "金融资料对象存储", description = "金融部按揭资料的私有上传和受控读取接口")
public class DistFinanceObjectStorageController {
    private static final String FINANCE_MATERIAL_FOLDER = "finance/material";

    private final ObjectStorageService objectStorageService;

    @PreAuthorize("@ss.hasPermi('dist:finance:add')")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "上传金融资料", description = "上传身份证明、收入证明等私有金融资料，返回可持久化的 OSS 对象键")
    public Result<ObjectStorageUploadVo> upload(@RequestParam("file") MultipartFile file) {
        return Result.success(objectStorageService.upload(file, FINANCE_MATERIAL_FOLDER, ObjectStorageAccessPolicy.PRIVATE));
    }

    @PreAuthorize("@ss.hasPermi('dist:finance:query')")
    @GetMapping("/presign")
    @Operation(summary = "获取金融资料访问地址", description = "仅允许读取金融资料私有目录中的对象，返回短时有效的预签名地址")
    public Result<String> presign(@RequestParam("objectKey") String objectKey) {
        if (objectKey == null || !objectKey.trim().startsWith(FINANCE_MATERIAL_FOLDER + "/")) {
            throw new ServiceException("不允许访问非金融资料对象");
        }
        return Result.success(objectStorageService.createPresignedGetUrl(null, objectKey.trim()));
    }
}
