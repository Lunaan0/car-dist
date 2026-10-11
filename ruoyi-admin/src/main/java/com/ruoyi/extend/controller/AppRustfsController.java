package com.ruoyi.extend.controller;

import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.annotation.RateLimiter;
import com.ruoyi.common.enums.LimitType;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.utils.AppSecurityUtils;
import com.ruoyi.server.service.CarModelCoverPresignService;
import com.ruoyi.server.service.ServiceTechnicianCertificateService;
import com.ruoyi.extend.entity.dto.ObjectStoragePresignUploadRequest;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.entity.vo.ObjectStoragePresignUploadVo;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.service.ObjectStorageDirectUploadService;
import com.ruoyi.extend.service.ObjectStorageObjectMetadata;
import com.ruoyi.extend.service.ObjectStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRange;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.List;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 对象存储接口。
 *
 * <p>RustFS 作为 S3 兼容服务接入。业务服务应注入 ObjectStorageService，
 * 并将 bucket、objectKey、accessPolicy 持久化，而不是保存会过期的访问地址。</p>
 */
@Validated
@RestController
@RequiredArgsConstructor
@Tag(name = "App对象存储", description = "App 端对象存储上传与临时访问接口")
public class AppRustfsController {

    private static final Logger log = LoggerFactory.getLogger(AppRustfsController.class);
    private static final String PUBLIC_OBJECT_PATH = "/app/storage/public/";
    private static final String CAR_MODEL_ORIGINAL_PREFIX = "car-model/original/";
    private static final String APP_STATIC_OBJECT_PREFIX = "app-static/figma-assets/";
    private static final String STATIC_CACHE_CONTROL = "public, max-age=31536000, immutable";
    private static final String PUBLIC_UPLOAD_CACHE_CONTROL = "public, max-age=3600";
    private static final String TECHNICIAN_CERTIFICATE_FOLDER = "technician-certificate";
    private static final String TECHNICIAN_COMPLETION_FOLDER = "technician-service-completion";
    private static final String FEEDBACK_FOLDER = "feedback";

    private final ObjectStorageService objectStorageService;
    private final ObjectStorageDirectUploadService directUploadService;
    private final CarModelCoverPresignService carModelCoverPresignService;
    private final ServiceTechnicianCertificateService technicianCertificateService;

    /**
     * 后端中转上传，适用于图片和小型附件。大文件应使用 presign-put 进行前端直传。
     */
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "上传对象存储文件", description = "使用 multipart/form-data 上传 file 字段；公开文件使用稳定直链，私有文件返回临时签名地址。")
    @PostMapping(value = {"/app/storage/upload", "/app/rustfs/upload"},
        consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<ObjectStorageUploadVo> upload(
            @Parameter(description = "上传文件，表单字段名固定为 file", required = true)
            @RequestParam("file") MultipartFile file,
            @Parameter(description = "业务目录前缀，例如 avatar、contract、order；为空时默认使用 common")
            @RequestParam(value = "folder", required = false) String folder,
            @Parameter(description = "访问策略；通用接口只允许 PUBLIC，私有文件必须由已完成业务鉴权的业务接口上传")
            @RequestParam(value = "accessPolicy", required = false) ObjectStorageAccessPolicy accessPolicy) {
        Long userId = AppSecurityUtils.getRequiredDistUserId();
        ensurePublicAccessPolicy(accessPolicy);
        return Result.success(objectStorageService.upload(file, resolveUploadFolder(folder, userId), accessPolicy));
    }

    /**
     * 兼容旧版 App 的上传响应字段。旧路径与新版对象存储接口共用同一套身份和内容校验，
     * 不再为协议字段差异保留独立 Controller 类。
     */
    @PostMapping(value = "/app/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "兼容旧版 App 文件上传", description = "保留旧版上传响应字段，文件仍写入公开对象存储桶。")
    public AjaxResult legacyUpload(@RequestParam("file") MultipartFile file) {
        // 身份失败交由统一异常处理，不记录成存储故障，避免匿名请求制造错误堆栈噪声。
        AppSecurityUtils.getRequiredDistUserId();
        try {
            ObjectStorageUploadVo result = objectStorageService.upload(
                file, "app/common", ObjectStorageAccessPolicy.PUBLIC);
            AjaxResult ajax = AjaxResult.success();
            ajax.put("url", result.getAccessUrl());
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

    /**
     * 通过业务服务的 8080 端口返回公开桶文件。公开桶中的目录由不同业务上传接口管理，
     * 不能只放行静态素材目录；对象键仍必须经过编码、路径穿越和空段校验。
     */
    @GetMapping("/app/storage/public/**")
    @RateLimiter(time = 60, count = 120, limitType = LimitType.IP)
    @Operation(summary = "读取公共对象存储文件", description = "经业务服务代理读取公共桶文件，避免客户端直接访问 OSS 服务端口")
    public ResponseEntity<StreamingResponseBody> getPublicObject(HttpServletRequest request) {
        String requestPath = request.getRequestURI().substring(request.getContextPath().length());
        if (!requestPath.startsWith(PUBLIC_OBJECT_PATH) || requestPath.length() == PUBLIC_OBJECT_PATH.length()) {
            throw new ServiceException("对象键不能为空");
        }
        String encodedObjectKey = requestPath.substring(PUBLIC_OBJECT_PATH.length());
        String lowerPath = encodedObjectKey.toLowerCase(java.util.Locale.ROOT);
        if (lowerPath.contains("%2e") || lowerPath.contains("%2f") || lowerPath.contains("%5c")
                || lowerPath.contains("%00")) {
            throw new ServiceException("不允许访问该公共对象");
        }
        final String objectKey;
        try {
            objectKey = org.springframework.web.util.UriUtils.decode(encodedObjectKey, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException exception) {
            throw new ServiceException("对象键编码不合法");
        }
        if (objectKey.isBlank() || objectKey.contains("\\") || objectKey.contains("..")
                || objectKey.indexOf('\0') >= 0
                || java.util.Arrays.stream(objectKey.split("/", -1)).anyMatch(segment -> segment.isBlank()
                || ".".equals(segment) || "..".equals(segment))) {
            throw new ServiceException("不允许访问该公共对象");
        }
        if (objectKey.startsWith(CAR_MODEL_ORIGINAL_PREFIX)) {
            // 公共代理必须显式屏蔽私有原图；配置允许公私桶共用时，桶名本身不能区分资源访问级别。
            throw new ServiceException("不允许通过公共地址读取车型原图");
        }

        ObjectStorageObjectMetadata object = objectStorageService.headPublicObjectByKey(objectKey);
        long totalSize = object.getSize();
        Long rangeStart = null;
        Long rangeEnd = null;
        String rangeHeader = request.getHeader(HttpHeaders.RANGE);
        String ifRange = request.getHeader(HttpHeaders.IF_RANGE);
        boolean headRequest = "HEAD".equalsIgnoreCase(request.getMethod());
        boolean honorRange = !headRequest && rangeHeader != null && !rangeHeader.isBlank();
        if (honorRange && ifRange != null && !ifRange.isBlank()
                && !matchesIfRange(ifRange, object.getEtag())) {
            honorRange = false;
        }
        if (honorRange) {
            try {
                List<HttpRange> ranges = HttpRange.parseRanges(rangeHeader);
                // 多段请求在本代理中退回完整响应；视频播放器使用的单段范围走 S3 原生 Range。
                if (ranges.size() == 1) {
                    HttpRange requestedRange = ranges.get(0);
                    long requestedStart = requestedRange.getRangeStart(totalSize);
                    long requestedEnd = requestedRange.getRangeEnd(totalSize);
                    if (requestedStart < 0 || requestedStart >= totalSize || requestedEnd < requestedStart) {
                        return ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                                .header(HttpHeaders.CONTENT_RANGE, "bytes */" + totalSize)
                                .<StreamingResponseBody>build();
                    }
                    rangeStart = requestedStart;
                    rangeEnd = Math.min(requestedEnd, totalSize - 1);
                }
            } catch (IllegalArgumentException ignored) {
                // 格式错误或不支持的范围单位按普通完整读取处理。
            }
        }

        long responseLength = rangeStart == null ? totalSize : rangeEnd - rangeStart + 1;
        HttpStatus responseStatus = rangeStart == null ? HttpStatus.OK : HttpStatus.PARTIAL_CONTENT;
        ResponseEntity.BodyBuilder response = ResponseEntity.status(responseStatus)
                .header(HttpHeaders.CACHE_CONTROL, cacheControlForPublicObject(objectKey))
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .contentType(resolveMediaType(objectKey, object.getContentType()))
                .contentLength(responseLength);
        if (object.getEtag() != null && !object.getEtag().isBlank()) {
            response.header(HttpHeaders.ETAG, object.getEtag());
        }
        if (rangeStart != null) {
            response.header(HttpHeaders.CONTENT_RANGE,
                    "bytes " + rangeStart + "-" + rangeEnd + "/" + totalSize);
        }
        if (headRequest) {
            return response.<StreamingResponseBody>build();
        }

        InputStream objectStream = objectStorageService.openPublicObjectStream(object, rangeStart, rangeEnd);
        return response.body(outputStream -> {
            try (InputStream inputStream = objectStream) {
                inputStream.transferTo(outputStream);
            }
        });
    }

    private boolean matchesIfRange(String ifRange, String etag) {
        if (etag == null || etag.isBlank() || etag.startsWith("W/")) {
            return false;
        }
        return ifRange.trim().equals(etag);
    }

    private MediaType resolveMediaType(String objectKey, String storedContentType) {
        if (storedContentType != null && !storedContentType.isBlank()) {
            try {
                MediaType storedType = MediaType.parseMediaType(storedContentType);
                boolean octetStream = "application".equalsIgnoreCase(storedType.getType())
                        && "octet-stream".equalsIgnoreCase(storedType.getSubtype());
                if (!octetStream) {
                    if (objectKey.toLowerCase(java.util.Locale.ROOT).endsWith(".mp4")
                            && "video".equalsIgnoreCase(storedType.getType())
                            && "mp4".equalsIgnoreCase(storedType.getSubtype())) {
                        return MediaType.parseMediaType("video/mp4");
                    }
                    return storedType;
                }
            } catch (IllegalArgumentException ignored) {
                // 历史对象可能没有规范的 Content-Type，继续按已校验对象键扩展名推断。
            }
        }
        return mediaTypeForStaticAsset(objectKey);
    }

    private String cacheControlForPublicObject(String objectKey) {
        return objectKey.startsWith(APP_STATIC_OBJECT_PREFIX)
                ? STATIC_CACHE_CONTROL : PUBLIC_UPLOAD_CACHE_CONTROL;
    }

    private MediaType mediaTypeForStaticAsset(String objectKey) {
        String lower = objectKey.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith(".png")) return MediaType.IMAGE_PNG;
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return MediaType.IMAGE_JPEG;
        if (lower.endsWith(".gif")) return MediaType.IMAGE_GIF;
        if (lower.endsWith(".webp")) return MediaType.parseMediaType("image/webp");
        if (lower.endsWith(".mp4")) return MediaType.parseMediaType("video/mp4");
        return MediaType.APPLICATION_OCTET_STREAM;
    }

    /**
     * 为现有对象生成临时签名访问地址。公开文件也可调用此接口，但通常应直接使用其稳定直链。
     */
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "生成公开对象临时访问地址", description = "根据 objectKey 生成有时效的签名地址。私有文件必须由完成资源归属校验的业务接口生成签名地址。")
    @GetMapping({"/app/storage/presign", "/app/rustfs/presign"})
    public Result<String> presign(
            @Parameter(description = "对象键，例如 avatar/2026/07/15/abc123.png", required = true)
            @RequestParam("objectKey") @NotBlank(message = "objectKey 不能为空") String objectKey) {
        // 该入口面向 App 用户生成公开桶对象的短时读取地址，因此既要求请求已认证，
        // 也要求认证主体是 AppLoginUser，避免后台管理登录态误用 App 资源接口。
        AppSecurityUtils.getRequiredDistUserId();
        if (objectKey.startsWith(CAR_MODEL_ORIGINAL_PREFIX)) {
            // 通用 App 预签名只服务公开资源，车型原图必须走后台权限校验后的预览接口。
            throw new ServiceException("不允许读取后台车型原图");
        }
        String presignedUrl = carModelCoverPresignService.supports(objectKey)
                ? carModelCoverPresignService.getPresignedUrl(objectKey)
                : objectStorageService.createPresignedGetUrl(null, objectKey);
        return Result.success(presignedUrl);
    }

    /**
     * 申请前端直传地址。客户端 PUT 完成后必须调用 confirm 接口，业务侧确认对象存在后才能写入业务表。
     */
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "申请前端直传地址", description = "校验文件名、类型和大小后返回短时 PUT 签名地址；大文件可绕过后端中转。")
    @PostMapping({"/app/storage/presign-put", "/app/rustfs/presign-put"})
    public Result<ObjectStoragePresignUploadVo> presignPut(
            @Valid @RequestBody ObjectStoragePresignUploadRequest request) {
        Long distUserId = AppSecurityUtils.getRequiredDistUserId();
        return Result.success(directUploadService.createUploadUrl(request, distUserId));
    }

    /**
     * 确认前端直传对象已存在。该接口仅验证对象元数据；业务记录写入和归属校验应由具体业务接口负责。
     */
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "确认前端直传完成", description = "通过 HeadObject 校验指定对象存在，并返回对象元数据和访问地址。")
    @PostMapping({"/app/storage/confirm", "/app/rustfs/confirm"})
    public Result<ObjectStorageUploadVo> confirm(
            @Parameter(description = "存储桶名，由申请直传接口返回", required = true)
            @RequestParam("bucket") @NotBlank(message = "bucket 不能为空") String bucket,
            @Parameter(description = "对象键", required = true)
            @RequestParam("objectKey") @NotBlank(message = "objectKey 不能为空") String objectKey) {
        Long distUserId = AppSecurityUtils.getRequiredDistUserId();
        return Result.success(directUploadService.confirmUpload(bucket, objectKey, distUserId));
    }

    /**
     * 通用 App 接口没有具体业务资源的归属信息，不能把私有文件的读取、上传和确认权限交给任意登录用户。
     * 私有桶仍由 ObjectStorageService 支持，但必须在合同、实名认证等具体业务服务完成授权后调用。
     */
    private void ensurePublicAccessPolicy(ObjectStorageAccessPolicy accessPolicy) {
        if (accessPolicy != null && accessPolicy != ObjectStorageAccessPolicy.PUBLIC) {
            throw new ServiceException("通用对象存储接口只允许上传公开文件");
        }
    }

    /** 技师资质属于个人敏感材料，必须进入私有桶，不能通过通用公开上传接口处理。 */
    @PreAuthorize("isAuthenticated()")
    @PostMapping(value = "/app/storage/technician-certificate/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "上传技师技能证明", description = "材料按当前 App 账户目录写入私有对象存储，业务数据仅保存 objectKey")
    public Result<ObjectStorageUploadVo> uploadTechnicianCertificate(@RequestParam("file") MultipartFile file) {
        return Result.success(technicianCertificateService.upload(AppSecurityUtils.getRequiredDistUserId(), file));
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/app/storage/technician-certificate/presign")
    @Operation(summary = "查看我的技师技能证明", description = "仅允许当前 App 账户读取自己目录内的私有证明材料")
    public Result<String> presignTechnicianCertificate(@RequestParam("objectKey") @NotBlank(message = "objectKey 不能为空") String objectKey) {
        return Result.success(technicianCertificateService.getMyCertificateUrl(AppSecurityUtils.getRequiredDistUserId(), objectKey));
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/app/storage/technician-certificate/preview")
    @Operation(summary = "预览我的技师技能证明", description = "校验材料归属后经业务服务返回文件内容，避免 App 直接访问对象存储内网地址")
    public void previewTechnicianCertificate(@RequestParam("objectKey") @NotBlank(message = "objectKey 不能为空") String objectKey,
                                             HttpServletResponse response) throws java.io.IOException {
        Path temporaryFile = technicianCertificateService.getMyCertificatePreviewFile(
            AppSecurityUtils.getRequiredDistUserId(), objectKey);
        try {
            response.setContentType(resolveMediaType(objectKey, null).toString());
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

    /**
     * 技师证明按当前登录账号归档，客户端传入的任意子目录均不会生效，避免借由 folder 参数
     * 将材料写入其他用户目录。其余业务目录保持原有上传规则，由各自业务接口自行约束。
     */
    private String resolveUploadFolder(String folder, Long userId) {
        String requestedFolder = folder == null ? "" : folder.trim();
        if (TECHNICIAN_CERTIFICATE_FOLDER.equals(requestedFolder)
                || requestedFolder.startsWith(TECHNICIAN_CERTIFICATE_FOLDER + "/")) {
            return TECHNICIAN_CERTIFICATE_FOLDER + "/" + userId;
        }
        // 完工图片是订单凭证，按上传技师账号分目录保存；完成订单时会用此前缀再次校验，
        // 因此客户端不能借由公开对象键把其他技师的图片写入当前订单。
        if (TECHNICIAN_COMPLETION_FOLDER.equals(requestedFolder)
                || requestedFolder.startsWith(TECHNICIAN_COMPLETION_FOLDER + "/")) {
            return TECHNICIAN_COMPLETION_FOLDER + "/" + userId;
        }
        // 反馈截图必须按当前用户隔离，提交反馈时会再次校验此前缀，防止引用他人上传内容。
        if (FEEDBACK_FOLDER.equals(requestedFolder)
                || requestedFolder.startsWith(FEEDBACK_FOLDER + "/")) {
            return FEEDBACK_FOLDER + "/" + userId;
        }
        return folder;
    }

}
