package com.ruoyi.extend.controller;

import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.config.S3ObjectStorageProperties;
import com.ruoyi.extend.entity.vo.CarModelCoverImagePairVo;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.server.service.CarModelCoverPresignService;
import com.ruoyi.extend.service.ObjectStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import jakarta.servlet.http.HttpServletResponse;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;

/**
 * 车源管理端对象存储接口。
 *
 * <p>App 端对象存储接口需要分销商身份，不能被运营后台的系统用户直接调用。
 * 车型封面属于面向选车页公开展示的资源，因此固定写入公开桶；业务表继续保存
 * 稳定的公网访问地址，以兼容既有 {@code car_model.image_path} 字段和 App 查询接口。</p>
 */
@RestController
@RequiredArgsConstructor
@Slf4j
@RequestMapping("/oss/storage")
@Tag(name = "车源管理对象存储", description = "车源管理端车型封面图上传接口")
public class DistObjectStorageController {

    private static final String CAR_MODEL_COVER_FOLDER = "car-model/cover";
    private static final String CAR_MODEL_DETAIL_FOLDER = "car-model/detail";
    private static final String CAR_MODEL_ORIGINAL_FOLDER = "car-model/original";
    private static final String CAR_MODEL_ORIGINAL_PREFIX = CAR_MODEL_ORIGINAL_FOLDER + "/";
    private static final int COVER_WIDTH = 1280;
    private static final int COVER_HEIGHT = 720;
    private static final long MAX_IMAGE_BYTES = 5L * 1024L * 1024L;
    private static final Set<String> ORIGINAL_IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");

    private final ObjectStorageService objectStorageService;
    private final CarModelCoverPresignService carModelCoverPresignService;
    private final S3ObjectStorageProperties objectStorageProperties;

    /**
     * 根据车型封面图对象键生成短时有效的 S3 预签名读取地址。
     *
     * <p>页面列表不持久化会过期的 URL，而是在每次查询后调用本接口获取当前访问地址。</p>
     */
    @PreAuthorize("@ss.hasPermi('dist:car:query')")
    @GetMapping("/presign")
    @Operation(summary = "获取车型封面图访问地址", description = "根据对象键生成短时有效的车型封面图 S3 预签名访问地址")
    public Result<String> presignCarModelCover(@RequestParam("objectKey") String objectKey) {
        if (!carModelCoverPresignService.supports(objectKey) || objectKey.startsWith(CAR_MODEL_ORIGINAL_PREFIX)) {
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

    /**
     * 上传车型详情图（保持原图比例，不做裁剪）。
     * 与封面图同权限；car-model/detail/ 前缀的管理端与 App presign 均已放行。
     */
    @PreAuthorize("@ss.hasPermi('dist:car:edit')")
    @PostMapping(value = "/car-model-detail-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "上传车型详情图", description = "上传公开车型详情图（JPG/PNG/WEBP，单张不超过5MB），返回用于 carModel detailImages 字段的对象键")
    public Result<ObjectStorageUploadVo> uploadCarModelDetailImage(@RequestParam("file") MultipartFile file) {
        validateImageSize(file);
        if (!ORIGINAL_IMAGE_EXTENSIONS.contains(fileExtension(file))) {
            throw new ServiceException("详情图仅支持 JPG、PNG、WEBP 格式");
        }
        return Result.success(objectStorageService.upload(file, CAR_MODEL_DETAIL_FOLDER, ObjectStorageAccessPolicy.PUBLIC));
    }

    /**
     * 同时保存后台裁剪产生的公开展示图和未裁剪的私有原图。
     * 若展示图校验或上传失败，立即删除本次已写入的原图，避免留下半组资源。
     */
    @PreAuthorize("@ss.hasPermi('dist:car:edit')")
    @PostMapping(value = "/car-model-cover-pair", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "上传车型裁剪图和原图", description = "保存 App 使用的16:9公开车型图，并私有保存供后台再次裁剪的原图")
    public Result<CarModelCoverImagePairVo> uploadCarModelCoverPair(
            @RequestParam("original") MultipartFile original,
            @RequestParam("cover") MultipartFile cover) {
        validateOriginalImage(original);
        validateJpegCover(cover);

        ObjectStorageUploadVo originalUpload = objectStorageService.upload(
                original, CAR_MODEL_ORIGINAL_FOLDER, ObjectStorageAccessPolicy.PRIVATE);
        try {
            ObjectStorageUploadVo coverUpload = objectStorageService.upload(
                    cover, CAR_MODEL_COVER_FOLDER, ObjectStorageAccessPolicy.PUBLIC);
            CarModelCoverImagePairVo result = new CarModelCoverImagePairVo();
            result.setOriginalImagePath(originalUpload.getObjectKey());
            result.setImagePath(coverUpload.getObjectKey());
            return Result.success(result);
        } catch (RuntimeException uploadFailure) {
            try {
                objectStorageService.delete(originalUpload.getBucket(), originalUpload.getObjectKey());
            } catch (RuntimeException cleanupFailure) {
                log.error("车型封面配对上传失败后清理私有原图失败: {}", originalUpload.getObjectKey(), cleanupFailure);
                uploadFailure.addSuppressed(cleanupFailure);
            }
            throw uploadFailure;
        }
    }

    /**
     * 通过同源后台接口读取私有原图，供 vue-cropper 绘制到 canvas 时避免跨域污染。
     * 对象键必须属于车型原图目录，且读取权限与车型查询权限一致。
     */
    @PreAuthorize("@ss.hasPermi('dist:car:query')")
    @GetMapping("/car-model-cover/original")
    @Operation(summary = "预览车型未裁剪原图", description = "校验车型原图目录后，通过后台同源响应流返回私有原图")
    public void previewCarModelOriginal(@RequestParam("objectKey") String objectKey,
                                        HttpServletResponse response) throws IOException {
        if (!isSafeOriginalObjectKey(objectKey)) {
            throw new ServiceException("不允许读取该车型原图");
        }
        String bucket = objectStorageProperties.getPrivateBucket();
        if (bucket == null || bucket.isBlank()) {
            throw new ServiceException("未配置私有文件桶");
        }

        Path temporaryFile = objectStorageService.downloadPrivateObjectToTemporaryFile(bucket, objectKey);
        try {
            MediaType mediaType = originalImageMediaType(objectKey);
            response.setContentType(mediaType.toString());
            response.setHeader("Content-Disposition", "inline");
            response.setHeader("Cache-Control", "private, no-store");
            response.setHeader("X-Content-Type-Options", "nosniff");
            response.setContentLengthLong(Files.size(temporaryFile));
            try (InputStream inputStream = Files.newInputStream(temporaryFile)) {
                inputStream.transferTo(response.getOutputStream());
                response.flushBuffer();
            }
        } finally {
            Files.deleteIfExists(temporaryFile);
        }
    }

    private void validateOriginalImage(MultipartFile original) {
        validateImageSize(original);
        if (!ORIGINAL_IMAGE_EXTENSIONS.contains(fileExtension(original))) {
            throw new ServiceException("原图仅支持 JPG、PNG、WEBP 格式");
        }
    }

    private void validateJpegCover(MultipartFile cover) {
        validateImageSize(cover);
        String extension = fileExtension(cover);
        if (!"jpg".equals(extension) && !"jpeg".equals(extension)) {
            throw new ServiceException("裁剪图必须为 JPEG 格式");
        }
        try (InputStream input = cover.getInputStream(); ImageInputStream imageInput = ImageIO.createImageInputStream(input)) {
            if (imageInput == null) {
                throw new ServiceException("裁剪图不是有效的 JPEG 图片");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInput);
            if (!readers.hasNext()) {
                throw new ServiceException("裁剪图不是有效的 JPEG 图片");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(imageInput, true, true);
                if (reader.getWidth(0) != COVER_WIDTH || reader.getHeight(0) != COVER_HEIGHT) {
                    throw new ServiceException("裁剪图尺寸必须为1280×720");
                }
            } finally {
                reader.dispose();
            }
        } catch (IOException exception) {
            throw new ServiceException("读取裁剪图失败");
        }
    }

    private String fileExtension(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getOriginalFilename() == null) {
            throw new ServiceException("图片文件不能为空");
        }
        return fileExtension(file.getOriginalFilename());
    }

    private void validateImageSize(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ServiceException("图片文件不能为空");
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw new ServiceException("图片大小不能超过5MB");
        }
    }

    private MediaType originalImageMediaType(String objectKey) {
        String extension = fileExtension(objectKey);
        if (!ORIGINAL_IMAGE_EXTENSIONS.contains(extension)) {
            throw new ServiceException("不允许读取该车型原图");
        }
        if ("jpg".equals(extension) || "jpeg".equals(extension)) return MediaType.IMAGE_JPEG;
        if ("png".equals(extension)) return MediaType.IMAGE_PNG;
        return MediaType.parseMediaType("image/webp");
    }

    private String fileExtension(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private boolean isSafeOriginalObjectKey(String objectKey) {
        if (objectKey == null || !objectKey.startsWith(CAR_MODEL_ORIGINAL_PREFIX)
                || objectKey.contains("\\") || objectKey.contains("..") || objectKey.indexOf('\0') >= 0) {
            return false;
        }
        for (String segment : objectKey.split("/", -1)) {
            if (segment.isBlank() || ".".equals(segment) || "..".equals(segment)) {
                return false;
            }
        }
        return true;
    }
}
