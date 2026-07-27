package com.ruoyi.extend.controller;

import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.backend.service.CarModelCoverPresignService;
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

/**
 * 车源管理端对象存储接口。
 *
 * <p>App 端对象存储接口需要分销商身份，不能被运营后台的系统用户直接调用。
 * 车型封面属于面向选车页公开展示的资源，因此固定写入公开桶；业务表继续保存
 * 稳定的公网访问地址，以兼容既有 {@code car_model.image_path} 字段和 App 查询接口。</p>
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/oss/storage")
@Tag(name = "车源管理对象存储", description = "车源管理端车型封面图上传接口")
public class DistObjectStorageController {

    private static final String CAR_MODEL_COVER_FOLDER = "car-model/cover";

    private final ObjectStorageService objectStorageService;
    private final CarModelCoverPresignService carModelCoverPresignService;

    /**
     * 根据车型封面图对象键生成短时有效的 S3 预签名读取地址。
     *
     * <p>页面列表不持久化会过期的 URL，而是在每次查询后调用本接口获取当前访问地址。</p>
     */
    @PreAuthorize("@ss.hasPermi('dist:car:query')")
    @GetMapping("/presign")
    @Operation(summary = "获取车型封面图访问地址", description = "根据对象键生成短时有效的车型封面图 S3 预签名访问地址")
    public Result<String> presignCarModelCover(@RequestParam("objectKey") String objectKey) {
        if (!carModelCoverPresignService.supports(objectKey)) {
            throw new ServiceException("不允许读取非车型封面文件");
        }
        return Result.success(carModelCoverPresignService.getPresignedUrl(objectKey));
    }

    /**
     * 上传车型封面图。
     *
     * <p>接口权限与车型编辑权限保持一致，避免拥有其他后台菜单权限的用户借此
     * 上传无关公开文件。对象存储服务统一完成大小、扩展名及 MIME 类型校验。</p>
     */
    @PreAuthorize("@ss.hasPermi('dist:car:edit')")
    @PostMapping(value = "/car-model-cover", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "上传车型封面图", description = "上传公开车型封面图，并返回可直接用于车型 imagePath 字段的稳定访问地址")
    public Result<ObjectStorageUploadVo> uploadCarModelCover(@RequestParam("file") MultipartFile file) {
        return Result.success(objectStorageService.upload(file, CAR_MODEL_COVER_FOLDER, ObjectStorageAccessPolicy.PUBLIC));
    }
}
