package com.ruoyi.server.entity.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.List;

/** 后台维护企宗电子签合同模板编号。 */
@Data
public class DistContractTemplateSaveDTO {
    private Long id;
    @NotBlank(message = "模板类型不能为空")
    private String templateKey;
    @NotBlank(message = "模板名称不能为空")
    private String templateName;
    private String templateCode;
    private String templateVersion;
    private String organizationRoleKey;
    private String personRoleKey;
    private String counterpartyOrganizationRoleKey;
    private String applicableCompanyType;
    private String providerCode;
    private String enabled;
    private String remark;
    /** 该模板允许由哪些公司主体作为签约甲方发起；当前配置应选择集团总部。 */
    private List<Long> signingCompanyIds;
    /** 发起方控件字段映射；企宗流程和签署控件本身不在本系统复制维护。 */
    private List<DistContractTemplateFieldMappingSaveDTO> fieldMappings;
}
