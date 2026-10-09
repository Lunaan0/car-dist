package com.ruoyi.server.service;

import com.ruoyi.server.config.MoneyGatewayProperties.Mode;
import com.ruoyi.server.config.MoneyGatewayProperties.Provider;
import com.ruoyi.server.provider.money.MoneyConfigurationRegistry;
import com.ruoyi.server.provider.money.WechatTradeBillMatcher;
import com.ruoyi.server.provider.money.WechatTradeBillParser;
import com.ruoyi.server.provider.money.WechatV3Client;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 微信交易账单与本地收退款流水的只读核对，不自动修改任何资金终态。 */
@Service
@RequiredArgsConstructor
public class MoneyDailyTradeBillCompareService {
    public record Result(int billRows, List<WechatTradeBillMatcher.Difference> differences) { }

    private final WechatV3Client wechat;
    private final MoneyConfigurationRegistry profiles;
    private final JdbcTemplate jdbc;

    public Result compareWechat(String profileId, LocalDate date) {
        var profile = profiles.require(profileId, Provider.WECHAT);
        if (profile.getMode() != Mode.PRODUCTION) throw new IllegalArgumentException("微信日账单只支持正式商户");
        var rows = WechatTradeBillParser.parse(wechat.downloadTradeBill(profileId, date), date);
        Map<String, WechatTradeBillMatcher.PaymentFact> payments = new HashMap<>();
        Map<String, WechatTradeBillMatcher.RefundFact> refunds = new HashMap<>();
        for (var row : rows) {
            if (!profile.getAppId().equals(row.appId())) continue;
            if (row.kind() == WechatTradeBillParser.Kind.PAYMENT) {
                jdbc.query("SELECT trade_no,channel_trade_no,amount_cents,status,business_settled FROM payment_transaction "
                    + "WHERE trade_no=? AND payment_environment='wechat_prod' AND merchant_id_snapshot=? AND app_id_snapshot=?",
                    rs -> { payments.put(row.tradeNo(), payment(rs)); },
                    row.tradeNo(), profile.getMerchantId(), profile.getAppId());
            } else {
                jdbc.query("SELECT r.refund_no,t.trade_no,r.channel_refund_no,r.amount_cents FROM payment_refund r "
                    + "JOIN payment_transaction t ON t.id=r.transaction_id WHERE r.refund_no=? "
                    + "AND t.payment_environment='wechat_prod' AND t.merchant_id_snapshot=? AND t.app_id_snapshot=?",
                    rs -> { refunds.put(row.refundNo(), new WechatTradeBillMatcher.RefundFact(
                        rs.getString("refund_no"), rs.getString("trade_no"),
                        rs.getString("channel_refund_no"), rs.getLong("amount_cents"))); },
                    row.refundNo(), profile.getMerchantId(), profile.getAppId());
            }
        }
        List<WechatTradeBillMatcher.PaymentFact> localPaid = jdbc.query(
            "SELECT trade_no,channel_trade_no,amount_cents,status,business_settled FROM payment_transaction "
                + "WHERE payment_environment='wechat_prod' AND merchant_id_snapshot=? AND app_id_snapshot=? "
                + "AND paid_time>=? AND paid_time<? AND status IN ('PAID','REFUNDING','REFUNDED')",
            (rs, index) -> payment(rs), profile.getMerchantId(), profile.getAppId(),
            Timestamp.valueOf(date.atStartOfDay()), Timestamp.valueOf(date.plusDays(1).atStartOfDay()));
        return new Result(rows.size(), WechatTradeBillMatcher.compare(rows, profile.getMerchantId(),
            profile.getAppId(), payments, refunds, localPaid));
    }

    private WechatTradeBillMatcher.PaymentFact payment(ResultSet rs) throws SQLException {
        return new WechatTradeBillMatcher.PaymentFact(rs.getString("trade_no"), rs.getString("channel_trade_no"),
            rs.getLong("amount_cents"), rs.getString("status"), rs.getBoolean("business_settled"));
    }
}
