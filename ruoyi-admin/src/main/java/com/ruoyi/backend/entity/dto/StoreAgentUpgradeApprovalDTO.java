package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StoreAgentUpgradeApprovalDTO {
    @NotBlank(message = "代理级别不能为空") private String targetLevel;
    @NotNull(message = "代理公司不能为空") private Long companyId;
    private Long parentId;
    private String reason;
}
