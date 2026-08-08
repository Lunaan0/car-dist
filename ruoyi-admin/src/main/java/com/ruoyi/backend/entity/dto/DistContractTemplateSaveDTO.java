package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** 后台维护腾讯电子签合同模板编号。 */
@Data
public class DistContractTemplateSaveDTO {
    private Long id;
    @NotBlank(message = "模板类型不能为空")
    private String templateKey;
    @NotBlank(message = "模板名称不能为空")
    private String templateName;
    private String templateCode;
    private String templateVersion;
    private String organizationRecipientId;
    private String personRecipientId;
    private String counterpartyOrganizationRecipientId;
    private String applicableCompanyType;
    private String providerCode;
    private String enabled;
    private String remark;
}
