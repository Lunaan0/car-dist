package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.dto.OwnerLicensePreferenceDTO;
import com.ruoyi.backend.service.OwnerLicenseApplicationService;
import com.ruoyi.backend.utils.AppSecurityUtils;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.service.ObjectStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "AppOwnerLicense", description = "车主本人牌证办理")
@RestController
@RequestMapping("/app/owner/license")
@RequiredArgsConstructor
public class AppOwnerLicenseController {
    private final OwnerLicenseApplicationService licenseApplicationService;
    private final ObjectStorageService objectStorageService;

    @Operation(summary = "查询本人订单的牌证办理进度")
    @GetMapping("/{orderId}")
    public AjaxResult get(@PathVariable Long orderId) {
        return AjaxResult.success(licenseApplicationService.get(AppSecurityUtils.getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "确认上牌城市和办理方式")
    @PostMapping("/{orderId}/preference")
    public AjaxResult preference(@PathVariable Long orderId, @Valid @RequestBody OwnerLicensePreferenceDTO dto) {
        return AjaxResult.success(licenseApplicationService.savePreference(
            AppSecurityUtils.getRequiredDistUserId(), orderId, dto));
    }

    @Operation(summary = "上传车主自办临牌资料（旧客户端兼容入口）")
    @PostMapping(value = "/{orderId}/selection", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AjaxResult selection(@PathVariable Long orderId,
                                @RequestParam String plateNo,
                                @RequestParam("file") MultipartFile file) {
        return uploadTempPlate(orderId, plateNo, file);
    }

    @Operation(summary = "上传车主自办临牌号码和凭证")
    @PostMapping(value = "/{orderId}/temp-plate", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AjaxResult tempPlate(@PathVariable Long orderId,
                                @RequestParam(required = false) String tempPlateNo,
                                @RequestParam("file") MultipartFile file) {
        return uploadTempPlate(orderId, tempPlateNo, file);
    }

    private AjaxResult uploadTempPlate(Long orderId, String tempPlateNo, MultipartFile file) {
        Long ownerUserId = AppSecurityUtils.getRequiredDistUserId();
        var license = licenseApplicationService.validateTempPlateUpload(ownerUserId, orderId, tempPlateNo);
        String previousObjectKey = license.getTempPlateObjectKey();
        var uploaded = objectStorageService.upload(file,
            "license/" + license.getId() + "/temp-plate", ObjectStorageAccessPolicy.PRIVATE);
        try {
            var result = licenseApplicationService.registerTempPlate(
                ownerUserId, orderId, tempPlateNo, uploaded.getObjectKey());
            if (previousObjectKey != null && !previousObjectKey.equals(uploaded.getObjectKey())) {
                // 新记录已提交成功，旧驳回凭证的清理失败不能反向删除当前有效凭证。
                try {
                    objectStorageService.delete(null, previousObjectKey);
                } catch (RuntimeException ignored) {
                    // 对象存储的生命周期清理可后续补偿，不能破坏已成功的业务提交。
                }
            }
            return AjaxResult.success(result);
        } catch (RuntimeException exception) {
            try {
                objectStorageService.delete(uploaded.getBucket(), uploaded.getObjectKey());
            } catch (RuntimeException cleanupException) {
                exception.addSuppressed(cleanupException);
            }
            throw exception;
        }
    }

    @Operation(summary = "上传本人订单的行驶证或机动车登记证书", description = "客户确认交车后逐项上传，资料由牌证部核对并归档")
    @PostMapping(value = "/{orderId}/archive-material", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AjaxResult archiveMaterial(@PathVariable Long orderId,
                                      @RequestParam String materialType,
                                      @RequestParam(required = false) String drivingLicenseNo,
                                      @RequestParam(required = false) String formalPlateNo,
                                      @RequestParam("file") MultipartFile file) {
        Long ownerUserId = AppSecurityUtils.getRequiredDistUserId();
        var license = licenseApplicationService.validateArchiveMaterialUpload(
            ownerUserId, orderId, materialType, drivingLicenseNo);
        boolean drivingLicense = OwnerLicenseApplicationService.ARCHIVE_MATERIAL_DRIVING_LICENSE
            .equals(materialType == null ? "" : materialType.trim().toUpperCase());
        String previousObjectKey = drivingLicense
            ? license.getDrivingLicenseObjectKey() : license.getRegistrationArchiveObjectKey();
        var uploaded = objectStorageService.upload(file,
            "license/" + license.getId() + "/archive", ObjectStorageAccessPolicy.PRIVATE);
        try {
            var result = licenseApplicationService.registerArchiveMaterial(
                ownerUserId, orderId, materialType, drivingLicenseNo, formalPlateNo, uploaded.getObjectKey());
            if (previousObjectKey != null && !previousObjectKey.equals(uploaded.getObjectKey())) {
                try {
                    objectStorageService.delete(null, previousObjectKey);
                } catch (RuntimeException ignored) {
                    // 新资料已经登记成功，旧对象清理失败交给对象存储生命周期任务补偿。
                }
            }
            return AjaxResult.success(result);
        } catch (RuntimeException exception) {
            try {
                objectStorageService.delete(uploaded.getBucket(), uploaded.getObjectKey());
            } catch (RuntimeException cleanupException) {
                exception.addSuppressed(cleanupException);
            }
            throw exception;
        }
    }
}
