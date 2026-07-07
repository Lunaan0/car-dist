package com.ruoyi.backend.controller.app;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistMaterial;
import com.ruoyi.backend.entity.dto.DistMaterialPageDTO;
import com.ruoyi.backend.entity.vo.MaterialAppVo;
import com.ruoyi.backend.entity.vo.MaterialPageVO;
import com.ruoyi.backend.enums.CommonPowerStatus;
import com.ruoyi.backend.enums.MaterialType;
import com.ruoyi.backend.service.IDistMaterialService;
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

import java.util.List;
import java.util.stream.Collectors;

@Tag(name = "AppMaterial", description = "App 营销素材接口")
@RestController
@RequestMapping("/app/material")
@RequiredArgsConstructor
public class AppMaterialController {

    private final IDistMaterialService distMaterialService;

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
        @Parameter(description = "关键词，支持标题和亮点模糊检索", example = "补贴")
        @RequestParam(required = false) String keyword) {
        DistMaterialPageDTO pageDTO = new DistMaterialPageDTO();
        pageDTO.setPageNum(pageNum);
        pageDTO.setPageSize(pageSize);
        pageDTO.setMaterialType(materialType);
        pageDTO.setCategoryName(categoryName);
        pageDTO.setTopicName(topicName);
        pageDTO.setApplicableModel(applicableModel);
        pageDTO.setKeyword(keyword);
        IPage<DistMaterial> result = distMaterialService.listAppPage(pageDTO);

        List<MaterialAppVo> records = result.getRecords().stream()
            .map(this::toVo)
            .collect(Collectors.toList());

        MaterialPageVO data = new MaterialPageVO();
        data.setTotal(result.getTotal());
        data.setPages(result.getPages());
        data.setCurrent(result.getCurrent());
        data.setSize(result.getSize());
        data.setRecords(records);
        return AjaxResult.success(data);
    }

    @Operation(summary = "查询营销素材详情", description = "根据素材ID查询已审核且已上架的营销素材详情，返回统一推广话术、价格口径和合规提示。")
    @GetMapping("/{id}")
    public AjaxResult detail(
        @Parameter(description = "素材ID", required = true, example = "100")
        @PathVariable Long id) {
        DistMaterial material = distMaterialService.getAppDetail(id);
        if (material == null) {
            return AjaxResult.error("素材不存在或暂不可用");
        }
        return AjaxResult.success(toVo(material));
    }

    private MaterialAppVo toVo(DistMaterial material) {
        MaterialAppVo vo = new MaterialAppVo();
        vo.setId(material.getId());
        vo.setTitle(material.getTitle());
        vo.setSubTitle(material.getSubTitle());
        vo.setMaterialType(material.getMaterialType() != null ? material.getMaterialType().getCode() : null);
        vo.setMaterialTypeName(material.getMaterialType() != null ? material.getMaterialType().getMessage() : null);
        vo.setCategoryName(material.getCategoryName());
        vo.setTopicName(material.getTopicName());
        vo.setFeatureTags(material.getFeatureTags());
        vo.setApplicableModel(material.getApplicableModel());
        vo.setCoverUrl(material.getCoverUrl());
        vo.setContentUrl(material.getContentUrl());
        vo.setContentText(material.getContentText());
        vo.setShareTitle(material.getShareTitle());
        vo.setShareDesc(material.getShareDesc());
        vo.setShareText(material.getShareText());
        vo.setPricePolicy(material.getPricePolicy());
        vo.setComplianceNotice(material.getComplianceNotice());
        vo.setPosterWidth(material.getPosterWidth());
        vo.setPosterHeight(material.getPosterHeight());
        vo.setVideoDuration(material.getVideoDuration());
        vo.setFileSize(material.getFileSize());
        vo.setAllowPreview(material.getAllowPreview() != null ? material.getAllowPreview().getCode() : CommonPowerStatus.DISABLED.getCode());
        vo.setAllowSave(material.getAllowSave() != null ? material.getAllowSave().getCode() : CommonPowerStatus.DISABLED.getCode());
        vo.setAllowShare(material.getAllowShare() != null ? material.getAllowShare().getCode() : CommonPowerStatus.DISABLED.getCode());
        vo.setAllowGenerate(material.getAllowGenerate() != null ? material.getAllowGenerate().getCode() : CommonPowerStatus.DISABLED.getCode());
        vo.setPublishStartTime(material.getPublishStartTime());
        vo.setPublishEndTime(material.getPublishEndTime());
        vo.setPublishedTime(material.getPublishedTime());
        return vo;
    }
}
