package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class DistMaterialAuditDTO {

    @NotNull(message = "素材ID不能为空")
    private Long id;

    /**
     * 1 审核通过，2 审核驳回
     */
    @Pattern(regexp = "[12]", message = "审核状态仅支持通过或驳回")
    private String auditStatus;

    private String auditRemark;
}
