package com.ruoyi.backend.controller.app.saleman;

import com.ruoyi.backend.entity.dto.SalesmanMaterialQueryDTO;
import com.ruoyi.backend.service.SalesmanMaterialService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** 业务员 App 推广素材库接口。 */
@Tag(name = "SalesmanMaterial", description = "App 业务员推广素材接口")
@RestController
@RequestMapping("/app/salesman/materials")
@RequiredArgsConstructor
public class SalesmanMaterialController {

    private final SalesmanMaterialService salesmanMaterialService;

    @Operation(summary = "查询推广素材列表", description = "仅查询总部已审核、已上架且处于有效期内的素材，返回素材卡片所需的原始业务字段。")
    @GetMapping
    public AjaxResult list(SalesmanMaterialQueryDTO queryDTO) {
        return AjaxResult.success(salesmanMaterialService.listForSalesman(getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "查询推广素材筛选项", description = "返回当前可见素材表中的专题和特质数据，不返回页面按钮或展示文案。")
    @GetMapping("/filters")
    public AjaxResult filters(@RequestParam(required = false) String materialType) {
        return AjaxResult.success(salesmanMaterialService.listFiltersForSalesman(getRequiredDistUserId(), materialType));
    }

    @Operation(summary = "查询推广素材详情", description = "返回当前可见素材的原始内容和必要的尺寸、分享、合规字段；不生成个人海报。")
    @GetMapping("/{materialId}")
    public AjaxResult detail(@PathVariable Long materialId) {
        return AjaxResult.success(salesmanMaterialService.getDetailForSalesman(getRequiredDistUserId(), materialId));
    }
}
