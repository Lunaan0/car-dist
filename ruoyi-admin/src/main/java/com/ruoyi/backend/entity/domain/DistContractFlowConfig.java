package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 一套腾讯电子签模板对应的可发布流程配置版本。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_contract_flow_config")
public class DistContractFlowConfig extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String configCode;
    private String contractType;
    private String providerCode;
    private Long templateId;
    private String templateCode;
    private String templateVersion;
    private String scopeType;
    private Long companyId;
    private String matchCompanyType;
    private String matchRoleType;
    private String matchBizType;
    private Integer priority;
    private Integer versionNo;
    private String status;
    private String flowType;
    private Boolean unordered;
    private Long deadlineSeconds;
    private Long remindedOnSeconds;
    private String customShowMap;
    private String archivePolicy;
    private String validationStatus;
    private String validationReport;
    private String publishedBy;
    private LocalDateTime publishedAt;
}
