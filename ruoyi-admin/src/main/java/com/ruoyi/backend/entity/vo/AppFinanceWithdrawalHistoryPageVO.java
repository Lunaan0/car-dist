package com.ruoyi.backend.entity.vo;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * 门店统一佣金钱包的提现记录分页结果。
 *
 * <p>统计摘要基于当前门店账号的全部历史申请计算，不能随着客户端当前加载页数或状态筛选而失真。</p>
 */
@Data
@Builder
public class AppFinanceWithdrawalHistoryPageVO {

    private Long total;
    private Long pages;
    private Long current;
    private Long size;
    private List<FinanceWithdrawalVO> records;

    /** 已付款提现申请的累计到账金额，单位分。 */
    private Long paidAmountCents;

    /** 当前门店账号的全部提现申请次数。 */
    private Long applicationCount;

    /** 审核中或待付款申请的金额，单位分。 */
    private Long processingAmountCents;
}
