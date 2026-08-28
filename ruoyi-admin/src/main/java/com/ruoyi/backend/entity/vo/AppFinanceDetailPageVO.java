package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * 门店端收益明细分页数据。
 *
 * <p>顶部收入、支出合计基于完整筛选结果计算，不能只统计当前加载的一页；
 * {@code records} 则只返回当前页，供小程序触底追加展示。</p>
 */
@Data
@Builder
@Schema(description = "门店端收益明细分页数据")
public class AppFinanceDetailPageVO {

    @Schema(description = "筛选结果总条数", example = "46")
    private Long total;

    @Schema(description = "总页数", example = "3")
    private Long pages;

    @Schema(description = "当前页码", example = "1")
    private Long current;

    @Schema(description = "每页条数", example = "20")
    private Long size;

    @Schema(description = "完整筛选结果的正向收益合计，单位分", example = "1209373")
    private Long totalIncomeCents;

    @Schema(description = "完整筛选结果的负向支出绝对值合计，单位分", example = "0")
    private Long totalExpenseCents;

    @Schema(description = "当前页收益记录，包含已入账台账和未入账预估佣金")
    private List<AppFinanceLedgerVO> records;
}
