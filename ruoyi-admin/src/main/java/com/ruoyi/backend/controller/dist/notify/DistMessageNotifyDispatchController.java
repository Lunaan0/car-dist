package com.ruoyi.backend.controller.dist.notify;

import com.ruoyi.backend.entity.dto.DistMessageNotifyDispatchDTO;
import com.ruoyi.backend.entity.vo.DistMessageNotifyDispatchVO;
import com.ruoyi.backend.service.IDistMessageNotifyService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/dist/message-notify")
@RequiredArgsConstructor
public class DistMessageNotifyDispatchController {

    private final IDistMessageNotifyService distMessageNotifyService;

    @PreAuthorize("@ss.hasPermi('dist:messageNotify:edit')")
    @Log(title = "消息与通知全局配置", businessType = BusinessType.OTHER)
    @PostMapping("/dispatch-test")
    public Result<DistMessageNotifyDispatchVO> dispatchTest(@Validated @RequestBody DistMessageNotifyDispatchDTO dto) {
        return Result.success(distMessageNotifyService.dispatchSceneNotification(dto));
    }
}
