package com.ruoyi.server.support;

/** 复用原创建/查询时间计算持久补偿间隔，进程重启不重置长期未知单的查询频率。 */
public final class MoneyReconcileSchedule {
    private MoneyReconcileSchedule() {}

    // 前5分钟30秒，1小时内60秒，1天内5分钟，更旧的单据15分钟；未知单持续查询。
    public static final String DUE_SQL = "(last_query_time IS NULL OR last_query_time <= DATE_SUB(NOW(), INTERVAL "
        + "(CASE WHEN status IN ('PAID','SUCCESS','FAILED','CLOSED') THEN 30 "
        + "WHEN create_time IS NULL OR create_time >= DATE_SUB(NOW(), INTERVAL 5 MINUTE) THEN 30 "
        + "WHEN create_time >= DATE_SUB(NOW(), INTERVAL 1 HOUR) THEN 60 "
        + "WHEN create_time >= DATE_SUB(NOW(), INTERVAL 1 DAY) THEN 300 ELSE 900 END) SECOND))";
}
