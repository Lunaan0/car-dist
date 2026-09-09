package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@Schema(description = "业务员提现申请结果")
public class SalesmanWithdrawalResultVO {

    @Schema(description = "提现申请ID")
    private Long id;

    @Schema(description = "提现申请单号")
    private String withdrawalNo;

    @Schema(description = "申请金额，单位分")
    private Long applyAmountCents;

    @Schema(description = "审核状态")
    private String auditStatus;
    private String payoutChannel;
    private String payoutStatus;
}
