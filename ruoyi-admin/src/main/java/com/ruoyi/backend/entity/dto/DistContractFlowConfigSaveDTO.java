package com.ruoyi.backend.entity.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 后台电子签流程配置保存参数。仅暴露安全白名单字段，不接受任意腾讯 JSON。 */
@Data
public class DistContractFlowConfigSaveDTO {
    private Long id;
    @NotBlank(message = "配置编码不能为空")
    private String configCode;
    @NotBlank(message = "合同类型不能为空")
    private String contractType;
    private String providerCode = "tencent_ess";
    private Long templateId;
    private String templateCode;
    private String templateVersion;
    private String scopeType = "GLOBAL";
    private Long companyId;
    private String matchCompanyType;
    private String matchRoleType;
    private String matchBizType;
    private Integer priority = 0;
    private String flowType;
    private Boolean unordered = Boolean.TRUE;
    @Min(value = 60, message = "流程截止时间至少为60秒")
    @Max(value = 315360000, message = "流程截止时间不能超过10年")
    private Long deadlineSeconds = 2592000L;
    private Long remindedOnSeconds;
    private String customShowMap;
    private String archivePolicy = "ASYNC";
    @Valid
    @NotEmpty(message = "至少配置一个流程参与方")
    private List<ParticipantSaveDTO> participants = new ArrayList<>();
    @Valid
    private List<FieldMappingSaveDTO> fieldMappings = new ArrayList<>();

    @Data
    public static class ParticipantSaveDTO {
        @NotBlank(message = "参与方角色不能为空")
        private String participantRole;
        @NotBlank(message = "参与方类型不能为空")
        private String participantType;
        private Integer approverType;
        private String recipientId;
        private String recipientSource = "CONFIG";
        private String customApproverTag;
        private Integer signOrder = 1;
        private String notifyType = "NONE";
        private Boolean required = Boolean.TRUE;
        private Boolean enabled = Boolean.TRUE;
    }

    @Data
    public static class FieldMappingSaveDTO {
        @NotBlank(message = "腾讯控件 ID 不能为空")
        @Size(max = 200, message = "腾讯控件 ID 不能超过200个字符")
        private String componentId;
        @Size(max = 120, message = "业务字段不能超过120个字符")
        private String sourceKey;
        private String valueType = "TEXT";
        private String transformType = "TEXT";
        private Boolean required = Boolean.FALSE;
        private String defaultValue;
        private Boolean enabled = Boolean.TRUE;
    }
}
