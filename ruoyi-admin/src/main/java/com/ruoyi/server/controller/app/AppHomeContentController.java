package com.ruoyi.server.controller.app;

import com.ruoyi.server.service.IDistHomeContentService;
import com.ruoyi.server.service.HomeFixedImageService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 车主首页运营内容接口。 */
@Tag(name = "AppHomeContent", description = "车主首页运营内容接口")
@RestController
@RequestMapping("/app/home/content")
@RequiredArgsConstructor
public class AppHomeContentController {

    private final IDistHomeContentService homeContentService;
    private final HomeFixedImageService fixedImageService;

    @GetMapping("/fixed-images")
    public AjaxResult fixedImages() {
        return AjaxResult.success(fixedImageService.listUrls());
    }

    @Operation(summary = "查询车主首页运营内容", description = "返回全部已启用的广告、学习视频和使用手册，广告媒体可为图片广告、视频广告或外部广告，按运营排序返回；数据库只保存 OSS 对象键，接口会在读取时生成媒体地址。")
    @GetMapping
    public AjaxResult list() {
        return AjaxResult.success(homeContentService.listEnabledForApp());
    }
}
