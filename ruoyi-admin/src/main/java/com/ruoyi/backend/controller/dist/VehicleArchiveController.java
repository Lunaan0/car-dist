package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.VehicleArchivePageDTO;
import com.ruoyi.backend.entity.vo.VehicleArchiveDetailVO;
import com.ruoyi.backend.entity.vo.VehicleArchiveListItemVO;
import com.ruoyi.backend.entity.vo.VehicleArchiveUrlVO;
import com.ruoyi.backend.service.VehicleArchiveService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 后台“一车一档”聚合查询和金融部购车发票归档入口。 */
@Tag(name = "VehicleArchive", description = "后台车辆电子档案")
@RestController
@RequestMapping("/vehicle-archive")
@RequiredArgsConstructor
public class VehicleArchiveController {

    private final VehicleArchiveService vehicleArchiveService;

    @Operation(summary = "分页查询车辆电子档案")
    @PreAuthorize("@ss.hasPermi('dist:vehicle-archive:list')")
    @GetMapping("/list")
    public Result<IPage<VehicleArchiveListItemVO>> list(VehicleArchivePageDTO query) {
        return Result.success(vehicleArchiveService.list(query));
    }

    @Operation(summary = "查询订单完整车辆档案")
    @PreAuthorize("@ss.hasPermi('dist:vehicle-archive:query')")
    @GetMapping("/orders/{orderId}")
    public Result<VehicleArchiveDetailVO> detail(@PathVariable Long orderId) {
        return Result.success(vehicleArchiveService.getAdminDetail(orderId));
    }

    @Operation(summary = "金融部上传购车发票", description = "全款须已付清；贷款须审批通过、首付已付且银行已放款。")
    @PreAuthorize("@ss.hasPermi('dist:vehicle-archive:invoice-upload')")
    @Log(title = "车辆档案购车发票", businessType = BusinessType.INSERT)
    @PostMapping("/orders/{orderId}/purchase-invoice")
    public Result<Long> uploadPurchaseInvoice(@PathVariable Long orderId,
                                               @RequestPart("file") MultipartFile file) {
        return Result.success(vehicleArchiveService.uploadPurchaseInvoice(orderId, file));
    }

    @Operation(summary = "预览车辆档案附件", description = "仅接收服务端生成的 sourceKey，并反查订单内真实对象键。")
    @PreAuthorize("@ss.hasPermi('dist:vehicle-archive:query')")
    @GetMapping("/orders/{orderId}/files/preview")
    public Result<VehicleArchiveUrlVO> preview(@PathVariable Long orderId,
                                               @RequestParam String sourceKey) {
        return Result.success(vehicleArchiveService.previewAdmin(orderId, sourceKey));
    }

    @Operation(summary = "下载车辆档案附件")
    @PreAuthorize("@ss.hasPermi('dist:vehicle-archive:download')")
    @GetMapping("/orders/{orderId}/files/download")
    public Result<VehicleArchiveUrlVO> download(@PathVariable Long orderId,
                                                @RequestParam String sourceKey) {
        return Result.success(vehicleArchiveService.downloadAdmin(orderId, sourceKey));
    }
}
