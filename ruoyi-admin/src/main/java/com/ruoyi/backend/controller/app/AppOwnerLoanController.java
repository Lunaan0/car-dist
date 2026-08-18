package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.service.OwnerLoanApplicationService;
import com.ruoyi.backend.entity.dto.OwnerLoanApplicationSaveDTO;
import com.ruoyi.backend.utils.AppSecurityUtils;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.service.ObjectStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import jakarta.validation.Valid;

import java.io.InputStream;
import java.net.URI;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;

@Tag(name = "AppOwnerLoan", description = "车主本人按揭资料")
@RestController
@RequestMapping("/app/owner/loan")
@RequiredArgsConstructor
public class AppOwnerLoanController {
    private final OwnerLoanApplicationService loanApplicationService;
    private final ObjectStorageService objectStorageService;

    @Operation(summary = "查询订单按揭资料和金融审核状态")
    @GetMapping("/{orderId}")
    public AjaxResult get(@PathVariable Long orderId) {
        return AjaxResult.success(loanApplicationService.get(
            AppSecurityUtils.getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "查询车主贷款申请表", description = "返回订单只读快照、申请金额、可编辑状态和车主已保存的申请信息")
    @GetMapping("/{orderId}/application")
    public AjaxResult application(@PathVariable Long orderId) {
        return AjaxResult.success(loanApplicationService.getApplication(
            AppSecurityUtils.getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "保存车主贷款申请表", description = "校验并保存车主申请信息，订单、车型、车价和申请金额始终以服务端快照为准")
    @PutMapping("/{orderId}/application")
    public AjaxResult saveApplication(@PathVariable Long orderId,
                                      @Valid @RequestBody OwnerLoanApplicationSaveDTO saveDTO) {
        return AjaxResult.success(loanApplicationService.saveApplication(
            AppSecurityUtils.getRequiredDistUserId(), orderId, saveDTO));
    }

    @Operation(summary = "上传并关联一份私有按揭资料")
    @PostMapping(value = "/{orderId}/materials", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AjaxResult upload(@PathVariable Long orderId,
                             @RequestParam String materialType,
                             @RequestParam(required = false) String materialName,
                             @RequestParam(required = false) Long replaceMaterialId,
                             @RequestParam("file") MultipartFile file) {
        Long ownerUserId = AppSecurityUtils.getRequiredDistUserId();
        // 格式、大小、资料归属和版本权限必须在写入私有对象前完成首轮校验，减少孤立对象。
        loanApplicationService.validateUpload(
            ownerUserId, orderId, materialType, materialName, replaceMaterialId, file);
        String folder = "finance/material/owner-" + ownerUserId + "/order-" + orderId
            + "/" + materialType.trim().toLowerCase();
        var uploaded = objectStorageService.upload(file, folder, ObjectStorageAccessPolicy.PRIVATE);
        try {
            var material = loanApplicationService.registerMaterial(ownerUserId, orderId, materialType,
                materialName, replaceMaterialId, uploaded.getOriginalFilename(), uploaded.getObjectKey(), file.getSize());
            return AjaxResult.success(loanApplicationService.toOwnerMaterialVO(material));
        } catch (RuntimeException exception) {
            /*
             * 上传前校验与登记之间仍可能发生并发状态流转。例如金融人员刚好将档案推进到放款，
             * 此时不能保留没有任何资料记录引用的新对象；原异常继续抛出，清理失败仅作为附加信息，
             * 不覆盖真正的业务失败原因。
             */
            try {
                objectStorageService.delete(uploaded.getBucket(), uploaded.getObjectKey());
            } catch (RuntimeException cleanupException) {
                exception.addSuppressed(cleanupException);
            }
            throw exception;
        }
    }

    @Operation(summary = "删除本人未提交的贷款资料",
        description = "仅允许删除贷款草稿中当前版本且尚未审核的资料，并同步清理私有存储文件")
    @DeleteMapping("/{orderId}/materials/{materialId}")
    public AjaxResult deleteMaterial(@PathVariable Long orderId, @PathVariable Long materialId) {
        return AjaxResult.success(loanApplicationService.deleteMaterial(
            AppSecurityUtils.getRequiredDistUserId(), orderId, materialId));
    }

    @Operation(summary = "提交完整资料给金融部审核")
    @PostMapping("/{orderId}/submit")
    public AjaxResult submit(@PathVariable Long orderId) {
        return AjaxResult.success(loanApplicationService.submit(
            AppSecurityUtils.getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "获取本人订单私有资料短时访问链接")
    @GetMapping("/{orderId}/materials/{materialId}/url")
    public AjaxResult materialUrl(@PathVariable Long orderId, @PathVariable Long materialId) {
        return AjaxResult.success(loanApplicationService.getMaterialUrl(
            AppSecurityUtils.getRequiredDistUserId(), orderId, materialId));
    }

    /**
     * 小程序通过应用自身的受信任域名读取资料内容。COS 预签名域名通常不在小程序下载白名单中，
     * 不能让客户端直接下载；这里先由业务服务完成订单、车主和资料归属校验，再服务端转发短期签名
     * 地址的响应流，不暴露私有对象键或要求额外配置 COS 域名白名单。
     */
    @Operation(summary = "读取本人订单的金融资料内容")
    @GetMapping("/{orderId}/materials/{materialId}/content")
    public ResponseEntity<StreamingResponseBody> materialContent(@PathVariable Long orderId,
                                                                  @PathVariable Long materialId) {
        Long ownerUserId = AppSecurityUtils.getRequiredDistUserId();
        String presignedUrl = loanApplicationService.getMaterialUrl(ownerUserId, orderId, materialId);
        String fileName = loanApplicationService.getMaterialFileName(ownerUserId, orderId, materialId);
        URLConnection connection;
        try {
            connection = URI.create(presignedUrl).toURL().openConnection();
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(30_000);
        } catch (Exception exception) {
            throw new IllegalStateException("初始化金融资料预览流失败", exception);
        }
        StreamingResponseBody body = outputStream -> {
            try (InputStream inputStream = connection.getInputStream()) {
                inputStream.transferTo(outputStream);
            }
        };
        String contentType = connection.getContentType();
        MediaType mediaType = contentType == null ? MediaType.APPLICATION_OCTET_STREAM : MediaType.parseMediaType(contentType);
        var response = ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.inline().filename(fileName, StandardCharsets.UTF_8).build().toString())
            .contentType(mediaType);
        long contentLength = connection.getContentLengthLong();
        if (contentLength >= 0) {
            response.contentLength(contentLength);
        }
        return response.body(body);
    }
}
