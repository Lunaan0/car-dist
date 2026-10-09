package com.ruoyi.server.service;

import com.ruoyi.server.config.MoneyGatewayProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.Map;

/** 只读资金补偿队列聚合，不返回账号、请求号或渠道报文，也不修改资金状态。 */
@Service
@RequiredArgsConstructor
public class MoneyReconcileMonitorService {
    public enum Area { PAYMENT, REFUND, PAYOUT }
    public record Backlog(boolean enabled,long pending,long overdue,long staleQueries,long unsettled,long failed,long expiredLeases) {
        public boolean needsAttention() {return enabled && (overdue>0 || staleQueries>0 || failed>0 || expiredLeases>0);}
    }
    private final MoneyGatewayProperties properties;
    private final JdbcTemplate jdbc;

    public Backlog collect(Area area) {
        boolean enabled=area==Area.PAYOUT?properties.isPayoutReconcileEnabled():properties.isPaymentReconcileEnabled();
        if(!enabled) return new Backlog(false,0,0,0,0,0,0);
        return switch(area) {
            case PAYMENT -> aggregate("payment_transaction",
                "channel_profile_id IS NOT NULL AND payment_environment<>'mock' AND (status='PENDING' OR (status='PAID' AND business_settled=0))",
                "status='PAID'","0");
            case REFUND -> aggregate("payment_refund r",
                "r.status IN ('PROCESSING','SUCCESS','FAILED') AND EXISTS (SELECT 1 FROM payment_transaction t WHERE t.id=r.transaction_id "
                    +"AND t.status='REFUNDING' AND t.channel_profile_id IS NOT NULL AND t.payment_environment<>'mock')",
                "status='SUCCESS'","status='FAILED'");
            case PAYOUT -> aggregate("payout_transaction","business_settled=0 AND status<>'NOT_STARTED'",
                "status IN ('SUCCESS','FAILED','CLOSED')","0");
        };
    }
    private Backlog aggregate(String table,String condition,String unsettled,String failed) {
        int overdue=Math.max(5,Math.min(10080,properties.getReconcileOverdueMinutes()));
        int stale=Math.max(5,Math.min(1440,properties.getReconcileStaleQueryMinutes()));
        // 表名和条件均来自上述固定分支；阈值用绑定参数，缺少时间的旧记录进入待核查统计。
        String sql="SELECT COUNT(*) pending, COALESCE(SUM(create_time IS NULL OR create_time<DATE_SUB(NOW(),INTERVAL ? MINUTE)),0) overdue, "
            +"COALESCE(SUM(last_query_time<DATE_SUB(NOW(),INTERVAL ? MINUTE) OR (last_query_time IS NULL AND "
            +"(create_time IS NULL OR create_time<DATE_SUB(NOW(),INTERVAL ? MINUTE)))),0) stale_queries, "
            +"COALESCE(SUM("+unsettled+"),0) unsettled, COALESCE(SUM("+failed+"),0) failed, "
            +"COALESCE(SUM(channel_lease_token IS NOT NULL AND (channel_lease_until IS NULL OR channel_lease_until<NOW())),0) expired_leases "
            +"FROM "+table+" WHERE "+condition;
        var row=jdbc.queryForMap(sql,overdue,stale,stale);
        return new Backlog(true,count(row,"pending"),count(row,"overdue"),count(row,"stale_queries"),count(row,"unsettled"),count(row,"failed"),count(row,"expired_leases"));
    }
    private long count(Map<String,Object> row,String key) {
        if(!(row.get(key) instanceof Number value) || value.longValue()<0) throw new IllegalStateException("资金监控统计不可用");
        return value.longValue();
    }
}
