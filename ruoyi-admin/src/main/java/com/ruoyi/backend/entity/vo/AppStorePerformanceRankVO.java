package com.ruoyi.backend.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 门店端人员业绩排名（TOP5）视图对象。
 *
 * <p>用于门店管理页面"人员业绩TOP5（本月）"模块，按成交订单数降序展示本月前5名员工。
 * 金额统一使用分返回，避免服务端在展示层提前格式化导致精度和本地化口径不一致。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AppStorePerformanceRankVO {

    /** 人员名称（真实姓名优先，否则取用户名） */
    private String name;

    /** 本月成交订单数（状态为 COMPLETED 的购车订单） */
    private Integer dealCount;

    /** 本月成交总金额（分），仅统计未取消订单 */
    private Long amountCents;
}
