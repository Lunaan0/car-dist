package com.ruoyi.server.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 后台批准资格申请时绑定已预创建的目标分公司和代理账号。 */
@Data
public class RegionPromotionApprovalDTO {
    @NotNull(message = "分公司主体不能为空")
    private Long companyId;
    @NotNull(message = "代理账号不能为空")
    private Long agentUserId;
    /** 打开审核弹窗时的申请更新时间（毫秒），用于拒绝提交旧弹窗。 */
    private Long applicationVersion;
    private String reason;
}
