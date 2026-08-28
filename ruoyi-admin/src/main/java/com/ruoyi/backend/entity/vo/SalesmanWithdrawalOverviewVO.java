package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@Schema(description = "业务员提现页面数据")
public class SalesmanWithdrawalOverviewVO {

    @Schema(description = "当前可提现金额，单位分")
    private Long availableAmountCents;

    @Schema(description = "已生成台账但尚待财务结算的金额，单位分；该金额不能直接提现")
    private Long pendingSettlementAmountCents;

    @Schema(description = "最低提现金额，单位分")
    private Long withdrawThresholdCents;

    @Schema(description = "当前绑定银行卡，未绑定时为空")
    private AppUserBankCardVO bankCard;

    @Schema(description = "是否存在审核中或待付款提现单")
    private Boolean hasPendingWithdrawal;

    @Schema(description = "最近一笔提现申请单号；从未申请时为空")
    private String latestWithdrawalNo;

    @Schema(description = "最近一笔提现申请审核状态；从未申请时为空")
    private String latestWithdrawalStatus;

    @Schema(description = "预计到账说明")
    private String estimatedArrivalText;
}
