package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 电子签渠道配置草稿；凭证等部署密钥不属于该 DTO。 */
@Data
public class DistElectronicSignChannelConfigSaveDTO {
    private Long id;
    @NotBlank(message = "配置编码不能为空")
    private String configCode;
    @NotBlank(message = "电子签渠道不能为空")
    private String providerCode;
    @NotBlank(message = "合同类型不能为空")
    private String contractType;
    @NotBlank(message = "适用范围不能为空")
    private String scopeType;
    private Long companyId;
    private String matchBizType;
    private Integer priority;
    @NotNull(message = "流程配置不能为空")
    private Long flowConfigId;
    private String remark;
}
