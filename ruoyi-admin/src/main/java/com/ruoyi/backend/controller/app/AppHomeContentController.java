package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.service.IDistHomeContentService;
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

    @Operation(summary = "查询车主首页运营内容", description = "返回已启用的广告、默认视频和使用手册。数据库只保存 OSS 对象键，接口会在读取时生成当前可用的媒体地址。")
    @GetMapping
    public AjaxResult list() {
        return AjaxResult.success(homeContentService.listEnabledForApp());
    }
}
