package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 小程序订阅弹窗结果。微信单次最多请求三个模板，因此服务端同步限制数量，避免客户端绕过平台约束。
 */
@Data
@Schema(description = "App 微信订阅授权结果")
public class AppWechatSubscribeAuthDTO {

    /*
    @Size(max = 3, message = "单次最多提交3个微信订阅模板")
    @Schema(description = "本次请求授权的模板ID")
    */
    @Size(max = 3, message = "At most three subscription templates are allowed")
    private List<String> templateIds;

    @Schema(description = "微信订阅弹窗返回的模板授权结果，accept 表示用户同意")
    private Map<String, String> authResults;
}
