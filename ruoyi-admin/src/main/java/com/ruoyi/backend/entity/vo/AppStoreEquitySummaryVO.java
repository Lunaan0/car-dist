package com.ruoyi.backend.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 门店股权汇总数据。
 *
 * <p>聚合当前店长所属门店的股权、期权和份额总额，以及发放记录统计。
 * 所有字段均为原始数据库聚合结果，不做展示层文案加工。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AppStoreEquitySummaryVO {

    /** 股权总额 */
    private BigDecimal totalEquityAmount;

    /** 期权总额 */
    private BigDecimal totalOptionAmount;

    /** 总份额 */
    private BigDecimal totalShareQuantity;

    /** 赠送主体 */
    private String grantSubject;

    /** 官方统一说明 */
    private String officialNotice;

    /** 发放记录总数 */
    private Integer grantCount;

    /** 已生效记录数 */
    private Integer activeCount;
}
