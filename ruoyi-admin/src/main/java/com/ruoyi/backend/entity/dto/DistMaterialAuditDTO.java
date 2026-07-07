package com.ruoyi.backend.entity.dto;

import lombok.Data;

@Data
public class DistMaterialAuditDTO {

    private Long id;

    /**
     * 1 审核通过，2 审核驳回
     */
    private String auditStatus;

    private String auditRemark;
}
