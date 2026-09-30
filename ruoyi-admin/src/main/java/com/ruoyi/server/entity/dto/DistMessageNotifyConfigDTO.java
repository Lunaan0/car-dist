package com.ruoyi.server.entity.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class DistMessageNotifyConfigDTO {

    @NotNull(message = "消息通知配置总开关不能为空")
    private Boolean configEnabled;

    @NotNull(message = "APP推送总开关不能为空")
    private Boolean appPushEnabled;

    @NotNull(message = "短信推送总开关不能为空")
    private Boolean smsEnabled;

    @NotNull(message = "微信消息总开关不能为空")
    private Boolean wechatEnabled;

    @Valid
    @NotEmpty(message = "通知场景配置不能为空")
    // 场景目录由服务端统一维护；不能使用固定数量校验，否则新增场景时会阻断配置保存。
    private List<DistMessageNotifySceneDTO> sceneConfigs;

    private String configDescription;

    private String noticeBarText;

    private Boolean aliyunConfigured;

    /** 阿里云短信服务端配置的统一签名名称；不包含 AccessKey 等敏感凭据。 */
    private String aliyunSignName;

    private List<String> aliyunTemplateScenes;

    private Boolean wechatConfigured;

    private List<String> wechatTemplateScenes;
}
