package com.ruoyi.extend.controller;

import com.ruoyi.common.core.domain.Result;
import com.ruoyi.backend.service.ICarOrderLicenseService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.service.ObjectStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** 牌证资料使用私有 OSS 存储，读取时按牌证权限生成短时地址。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/oss/storage/license-material")
@Tag(name = "牌证资料对象存储", description = "上牌资料、受理凭证和归档文件的私有上传及受控读取接口")
public class DistLicenseObjectStorageController {
    private final ObjectStorageService objectStorageService;
    private final ICarOrderLicenseService licenseService;

    @PreAuthorize("@ss.hasPermi('dist:car-order-license:edit')")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "上传牌证私有资料", description = "按上牌资料、临牌凭证、受理凭证或归档类型上传私有文件，并返回可持久化的 OSS 对象键")
    public Result<ObjectStorageUploadVo> upload(@RequestParam("file") MultipartFile file,
                                                @RequestParam("licenseId") Long licenseId,
                                                @RequestParam("category") String category) {
        // 先在业务层校验经办范围；目录嵌入工单ID，后续登记和读取均可验证文件归属。
        licenseService.listMaterials(licenseId);
        return Result.success(objectStorageService.upload(file, resolveFolder(licenseId, category), ObjectStorageAccessPolicy.PRIVATE));
    }

    @PreAuthorize("@ss.hasPermi('dist:car-order-license:query')")
    @GetMapping("/presign")
    @Operation(summary = "获取牌证资料预览地址", description = "校验牌证资料归属后返回短时有效的在线预览地址")
    public Result<String> presign(@RequestParam("licenseId") Long licenseId,
                                  @RequestParam("objectKey") String objectKey) {
        return Result.success(licenseService.getPresignedObjectUrl(licenseId, objectKey));
    }

    @PreAuthorize("@ss.hasPermi('dist:car-order-license:query')")
    @GetMapping("/preview")
    @Operation(summary = "在线查看牌证资料", description = "校验牌证资料归属后由应用服务代理返回文件流，避免对象存储强制下载")
    public void preview(@RequestParam("licenseId") Long licenseId,
                        @RequestParam("objectKey") String objectKey,
                        HttpServletResponse response) throws IOException {
        Path temporaryFile = licenseService.getObjectPreviewFile(licenseId, objectKey);
        try {
            MediaType mediaType = MediaTypeFactory.getMediaType(objectKey).orElse(MediaType.APPLICATION_OCTET_STREAM);
            response.setContentType(mediaType.toString());
            response.setHeader("Content-Disposition", "inline");
            response.setContentLengthLong(Files.size(temporaryFile));
            try (InputStream inputStream = Files.newInputStream(temporaryFile)) {
                // 保持在已完成 JWT 和牌证权限校验的当前请求中写出，避免异步二次派发丢失认证上下文。
                inputStream.transferTo(response.getOutputStream());
                response.flushBuffer();
            }
        } finally {
            Files.deleteIfExists(temporaryFile);
        }
    }

    @PreAuthorize("@ss.hasPermi('dist:car-order-license:query')")
    @GetMapping("/download")
    @Operation(summary = "获取牌证资料下载地址", description = "校验牌证资料归属后返回短时有效的附件下载地址，并保留资料原始文件名")
    public Result<String> download(@RequestParam("licenseId") Long licenseId,
                                   @RequestParam("objectKey") String objectKey) {
        return Result.success(licenseService.getPresignedDownloadUrl(licenseId, objectKey));
    }

    private String resolveFolder(Long licenseId, String category) {
        if (licenseId == null || licenseId <= 0) throw new ServiceException("牌证工单ID不合法");
        if ("material".equals(category)) return "license/" + licenseId + "/material";
        if ("temp-plate".equals(category)) return "license/" + licenseId + "/temp-plate";
        if ("voucher".equals(category)) return "license/" + licenseId + "/voucher";
        if ("archive".equals(category)) return "license/" + licenseId + "/archive";
        if ("mortgage".equals(category)) return "license/" + licenseId + "/mortgage";
        throw new ServiceException("牌证资料分类只能为material、temp-plate、voucher、archive或mortgage");
    }
}
