package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 主体×模板联机校验结果及模板展示信息。 */
@Data
public class DistCompanyTemplateValidationVO {
    private Long companyId;
    private Long templateId;
    private String templateKey;
    private String templateName;
    private String templateCode;
    private String templateVersion;
    private String applicableCompanyType;
    private String enabled;
    private String validationStatus;
    private String validationMessage;
    private String subjectFingerprint;
    private String templateFingerprint;
    private LocalDateTime validatedAt;
}
