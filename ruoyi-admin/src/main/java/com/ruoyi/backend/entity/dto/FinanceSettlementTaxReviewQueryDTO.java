package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 结算单逐笔核税分页查询参数。 */
@Data
public class FinanceSettlementTaxReviewQueryDTO {
    private Integer pageNum = 1;
    private Integer pageSize = 20;
}
