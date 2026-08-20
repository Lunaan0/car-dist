package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 后台批准资格申请时选择的既有分公司和预先创建代理账号。 */
@Data
public class RegionPromotionApprovalDTO {
    @NotNull
    private Long companyId;
    @NotNull
    private Long agentUserId;
    private String reason;
}
