package com.ruoyi.backend.entity.vo;

import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.Data;

/** 结算单逐笔核税分页及全量汇总。 */
@Data
public class FinanceSettlementTaxReviewVO {
    private FinanceSettlementVO settlement;
    private IPage<FinanceSettlementTaxItemVO> page;
    private Long grossAmountCents;
    private Long computedTaxCents;
    private Long finalTaxCents;
    private Long netAmountCents;
    private Integer manuallyAdjustedCount;
    private Integer unadjustedCount;
    private Long version;
}
