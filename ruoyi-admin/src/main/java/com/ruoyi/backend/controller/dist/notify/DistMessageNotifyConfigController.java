package com.ruoyi.backend.controller.dist.notify;

import com.ruoyi.backend.entity.dto.DistMessageNotifyConfigDTO;
import com.ruoyi.backend.entity.dto.DistMessageNotifyDispatchDTO;
import com.ruoyi.backend.entity.dto.DistMessageNotifyTestSmsDTO;
import com.ruoyi.backend.entity.vo.DistMessageNotifyDispatchVO;
import com.ruoyi.backend.service.DistMessageNotifyService;
import com.ruoyi.backend.service.IDistMessageNotifyConfigService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.extend.model.AliyunSmsSendResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/dist/message-notify")
@RequiredArgsConstructor
public class DistMessageNotifyConfigController {

    private final IDistMessageNotifyConfigService distMessageNotifyConfigService;
    private final DistMessageNotifyService distMessageNotifyService;

    @PreAuthorize("@ss.hasPermi('dist:messageNotify:query')")
    @GetMapping("/config")
    public Result<DistMessageNotifyConfigDTO> getConfig() {
        return Result.success(distMessageNotifyConfigService.getConfig());
    }

    @PreAuthorize("@ss.hasPermi('dist:messageNotify:edit')")
    @Log(title = "消息与通知全局配置", businessType = BusinessType.UPDATE)
    @PutMapping("/config")
    public Result<Void> saveConfig(@Validated @RequestBody DistMessageNotifyConfigDTO dto) {
        distMessageNotifyConfigService.saveConfig(dto);
        return Result.success();
    }

    /**
     * 短信测试会实际调用供应商并产生费用，必须与配置保存共用总部编辑权限。
     * 不能作为匿名接口暴露，否则任意请求都可以借助已配置的短信账户向外发送消息。
     */
    @PreAuthorize("@ss.hasPermi('dist:messageNotify:edit')")
    @Log(title = "消息与通知全局配置", businessType = BusinessType.OTHER)
    @PostMapping("/test-sms")
    public Result<AliyunSmsSendResult> testSms(@Validated @RequestBody DistMessageNotifyTestSmsDTO dto) {
        return Result.success(distMessageNotifyConfigService.sendTestSms(dto));
    }

    @PreAuthorize("@ss.hasPermi('dist:messageNotify:edit')")
    @Log(title = "消息与通知全局配置", businessType = BusinessType.OTHER)
    @PostMapping("/dispatch-test")
    public Result<DistMessageNotifyDispatchVO> dispatchTest(
        @Validated @RequestBody DistMessageNotifyDispatchDTO dto) {
        return Result.success(distMessageNotifyService.dispatchSceneNotification(dto));
    }
}
