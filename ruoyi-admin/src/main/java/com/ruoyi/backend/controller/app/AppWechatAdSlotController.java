package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.vo.AppWechatAdSlotVO;
import com.ruoyi.backend.service.IDistWechatAdSlotService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 车主端微信流量主广告位读取接口。 */
@Tag(name = "AppWechatAdSlot", description = "车主端微信流量主广告位读取接口")
@RestController
@RequestMapping("/app/ad-slots")
@RequiredArgsConstructor
public class AppWechatAdSlotController {

    private final IDistWechatAdSlotService wechatAdSlotService;

    @Operation(summary = "查询已启用微信广告位", description = "仅返回已启用广告位的微信组件配置；广告位不存在或已停用时data为null，客户端不应保留空白区域。")
    @GetMapping("/{slotCode}")
    public AjaxResult getEnabledSlot(@PathVariable String slotCode) {
        AppWechatAdSlotVO slot = wechatAdSlotService.getEnabledForApp(slotCode);
        return AjaxResult.success(slot);
    }
}
