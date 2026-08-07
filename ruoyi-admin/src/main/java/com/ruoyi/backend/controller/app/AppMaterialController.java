package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.dto.SalesmanMaterialQueryDTO;
import com.ruoyi.backend.service.SalesmanMaterialService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

@Tag(name = "AppMaterial", description = "App 营销素材接口")
@RestController
@RequestMapping("/app/material")
@RequiredArgsConstructor
public class AppMaterialController {

    private final SalesmanMaterialService salesmanMaterialService;

    @Operation(summary = "查询营销素材列表", description = "分页查询已审核且已上架的海报、短视频和推广文案，支持按类型、分类、专题和关键词筛选。")
    @GetMapping("/list")
    public AjaxResult list(
        @Parameter(description = "页码", example = "1")
        @RequestParam(defaultValue = "1") Integer pageNum,
        @Parameter(description = "每页条数", example = "10")
        @RequestParam(defaultValue = "10") Integer pageSize,
        @Parameter(description = "素材类型：poster 海报 / video 短视频 / article 推广文案", example = "poster")
        @RequestParam(required = false) String materialType,
        @Parameter(description = "分类名称", example = "新品上市")
        @RequestParam(required = false) String categoryName,
        @Parameter(description = "专题名称", example = "七月门店活动")
        @RequestParam(required = false) String topicName,
        @Parameter(description = "适用车型", example = "XRS7")
        @RequestParam(required = false) String applicableModel,
        @Parameter(description = "特质标签，按单个标签精确筛选", example = "大空间")
        @RequestParam(required = false) String featureTag,
        @Parameter(description = "关键词，支持标题和亮点模糊检索", example = "补贴")
        @RequestParam(required = false) String keyword) {
        // 历史地址保留用于平滑升级，但身份、可见性和返回字段必须与业务员正式入口完全一致。
        SalesmanMaterialQueryDTO queryDTO = new SalesmanMaterialQueryDTO();
        queryDTO.setPageNum(pageNum);
        queryDTO.setPageSize(pageSize);
        queryDTO.setMaterialType(materialType);
        queryDTO.setCategoryName(categoryName);
        queryDTO.setTopicName(topicName);
        queryDTO.setApplicableModel(applicableModel);
        // 业务员端与门店端的展览素材页都已经按 featureTag 发起筛选请求，
        // 统一入口需要继续接住这个原始查询参数，避免前端界面已有筛选项但后端实际未生效。
        queryDTO.setFeatureTag(featureTag);
        queryDTO.setKeyword(keyword);
        return AjaxResult.success(salesmanMaterialService.listForAppViewer(getRequiredDistUserId(), queryDTO));
    }

    @Operation(summary = "查询营销素材筛选项", description = "返回当前登录用户可见素材中的专题和特质原始值，门店端与业务员端共用。")
    @GetMapping("/filters")
    public AjaxResult filters(
        @Parameter(description = "素材类型：poster 海报 / video 短视频 / article 推广文案", example = "poster")
        @RequestParam(required = false) String materialType) {
        return AjaxResult.success(salesmanMaterialService.listFiltersForAppViewer(getRequiredDistUserId(), materialType));
    }

    @Operation(summary = "查询营销素材详情", description = "根据素材ID查询已审核且已上架的营销素材详情，返回统一推广话术、价格口径和合规提示。")
    @GetMapping("/{id}")
    public AjaxResult detail(
        @Parameter(description = "素材ID", required = true, example = "100")
        @PathVariable Long id) {
        return AjaxResult.success(salesmanMaterialService.getDetailForAppViewer(getRequiredDistUserId(), id));
    }

}
