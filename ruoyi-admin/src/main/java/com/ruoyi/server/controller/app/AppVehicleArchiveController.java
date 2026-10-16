package com.ruoyi.server.controller.app;

import com.ruoyi.server.service.VehicleArchiveService;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.exception.ServiceException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.ruoyi.server.utils.AppSecurityUtils.getRequiredDistUserId;

/** 车主本人可见的车辆电子档案；内部金融、审批及抵押资料由服务层统一裁剪。 */
@Tag(name = "AppVehicleArchive", description = "车主车辆电子档案")
@RestController
@RequestMapping("/app/order")
@RequiredArgsConstructor
public class AppVehicleArchiveController {

    private final VehicleArchiveService vehicleArchiveService;

    @Operation(summary = "查询本人订单车辆档案")
    @GetMapping("/{orderId}/vehicle-archive")
    public AjaxResult detail(@PathVariable Long orderId) {
        return AjaxResult.success(vehicleArchiveService.getAppDetail(getRequiredDistUserId(), orderId));
    }

    @Operation(summary = "预览本人车辆档案附件", description = "sourceKey 必须属于本人订单且属于客户可见分类。")
    @GetMapping("/{orderId}/vehicle-archive/files/preview")
    public AjaxResult preview(@PathVariable Long orderId, @RequestParam String sourceKey) {
        return AjaxResult.success(vehicleArchiveService.previewApp(
            getRequiredDistUserId(), orderId, sourceKey));
    }

    @Operation(summary = "读取本人车辆档案附件", description = "校验订单归属和资料来源后，经 App 服务域名返回附件内容。")
    @GetMapping("/{orderId}/vehicle-archive/files/content/archive.{extension}")
    public void vehicleArchiveFileContent(@PathVariable Long orderId,
                                          @PathVariable String extension,
                                          @RequestParam String sourceKey,
                                          HttpServletResponse response) throws java.io.IOException {
        if (extension == null || !extension.matches("(?i)[a-z0-9]{1,10}")) {
            throw new ServiceException("档案文件格式参数无效");
        }

        VehicleArchiveService.TemporaryArchiveFile file = vehicleArchiveService.downloadAppArchiveFile(
            getRequiredDistUserId(), orderId, sourceKey);
        Path temporaryFile = file.path();
        try {
            response.setContentType(file.contentType() == null ? "application/octet-stream" : file.contentType());
            // URL 和响应头保留扩展名，确保 App 临时文件能交给原生预览器识别格式。
            response.setHeader("Content-Disposition", "inline; filename=\"vehicle-archive." + extension + "\"");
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
}
