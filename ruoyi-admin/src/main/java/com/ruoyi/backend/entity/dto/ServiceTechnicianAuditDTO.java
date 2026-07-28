package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/** 后台审核技师申请。 */
@Data
public class ServiceTechnicianAuditDTO {
    @NotNull(message = "技师 ID 不能为空")
    private Long technicianId;
    @NotBlank(message = "审核结果不能为空")
    private String auditStatus;
    private String auditRemark;

    /**
     * 指定时只审核这些待审核技能，用于已入驻技师后续补充技能。
     * 不传时审核整份首次入驻申请中的全部待审核技能，并同步改变技师档案审核状态。
     */
    private List<Long> skillIds;
}
