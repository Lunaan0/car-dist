package com.ruoyi.server.controller.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.ruoyi.extend.config.AliyunSmsReceiptProperties;
import com.ruoyi.server.service.IAppAuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 阿里云 SmsReport HTTP 批量推送入口；只处理本系统产生的密码重置 OutId。 */
@RestController
@RequestMapping("/app/sms-receipt")
@RequiredArgsConstructor
public class AliyunSmsReceiptController {
    private final AliyunSmsReceiptProperties receiptProperties;
    private final IAppAuthService appAuthService;

    @PostMapping("/{token}")
    public ResponseEntity<java.util.Map<String, Object>> receive(@PathVariable String token, @RequestBody JsonNode reports) {
        if (receiptProperties.getCallbackToken() == null || receiptProperties.getCallbackToken().isBlank()
            || !receiptProperties.getCallbackToken().equals(token) || !reports.isArray()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        for (JsonNode report : reports) {
            String outId = report.path("out_id").asText();
            if (outId.matches("[a-fA-F0-9]{32}")) {
                appAuthService.handlePasswordResetSmsReceipt(outId, report.path("success").asBoolean(false));
            }
        }
        return ResponseEntity.ok(java.util.Map.of("code", 0, "msg", "接收成功"));
    }
}
