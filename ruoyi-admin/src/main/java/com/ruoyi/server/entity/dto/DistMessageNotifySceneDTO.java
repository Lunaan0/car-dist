package com.ruoyi.server.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class DistMessageNotifySceneDTO {

    @NotBlank(message = "通知场景编码不能为空")
    private String sceneCode;

    private String sceneName;

    @NotBlank(message = "业务分类编码不能为空")
    private String businessTypeCode;

    private String businessTypeName;

    private String sceneDescription;

    @NotBlank(message = "通知场景触发时机编码不能为空")
    private String triggerTimingCode;

    private String triggerTimingName;

    private String receiverScope;

    @NotNull(message = "通知场景总开关不能为空")
    private Boolean sceneEnabled;

    @NotNull(message = "通知场景的APP推送开关不能为空")
    private Boolean appPushEnabled;

    private String appPushTitleTemplate;

    private String appPushContentTemplate;

    private String appPushRedirectPath;

    @NotNull(message = "通知场景的短信推送开关不能为空")
    private Boolean smsEnabled;

    private String smsSignName;

    private String smsTemplateCode;

    /** 服务端按场景配置的模板回退值，只读展示；空的 smsTemplateCode 才会使用此值。 */
    private String smsProviderTemplateCode;

    private String smsContentExample;

    @NotNull(message = "通知场景的微信消息开关不能为空")
    private Boolean wechatEnabled;

    private String wechatTemplateId;

    private String wechatPagePath;

    private String wechatContentExample;

    private Integer sortOrder;

    private String remark;

    /**
     * 当前场景可插入的模板变量，由服务端目录生成并只读返回。
     * 客户端即使回传该字段，持久化清洗过程也不会使用它。
     */
    private List<DistMessageNotifyTemplateVariableDTO> templateVariables;
}
