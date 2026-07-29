package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 后台审核技师申请。 */
@Data
public class ServiceTechnicianAuditDTO {
    @NotNull(message = "技师 ID 不能为空")
    private Long technicianId;
    @NotBlank(message = "审核结果不能为空")
    private String auditStatus;
    private String auditRemark;

    /** 每次审核只能处理一项具体技能，禁止整份申请批量通过或驳回。 */
    @NotNull(message = "技能 ID 不能为空")
    private Long skillId;
}
