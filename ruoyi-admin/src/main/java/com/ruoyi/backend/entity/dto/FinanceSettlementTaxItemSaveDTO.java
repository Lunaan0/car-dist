package com.ruoyi.backend.entity.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** 当前页逐笔核税保存参数。 */
@Data
public class FinanceSettlementTaxItemSaveDTO {
    /** 读取复核页时返回的结算单版本，避免并发覆盖。 */
    private Long version;

    @Size(max = 500, message = "税额调整原因不能超过500个字符")
    private String reason;

    @Valid
    @Size(max = 200, message = "单次最多保存200笔核税明细")
    private List<Item> items;

    @Data
    public static class Item {
        private Long ledgerId;
        private Long taxAmountCents;
    }
}
