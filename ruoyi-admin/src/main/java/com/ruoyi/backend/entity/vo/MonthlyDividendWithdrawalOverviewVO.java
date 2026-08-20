package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

/** 区域代理月度分红提现页的汇总数据，不包含任何订单级来源字段。 */
@Data
@Builder
@Schema(description = "区域代理月度分红提现页面数据")
public class MonthlyDividendWithdrawalOverviewVO {
    @Schema(description = "当前可提现的月度税后分红，单位分")
    private Long availableAmountCents;

    @Schema(description = "最低提现金额，单位分")
    private Long withdrawThresholdCents;

    @Schema(description = "当前绑定银行卡，未绑定时为空")
    private AppUserBankCardVO bankCard;

    @Schema(description = "是否存在审核中或待付款提现单")
    private Boolean hasPendingWithdrawal;
}
