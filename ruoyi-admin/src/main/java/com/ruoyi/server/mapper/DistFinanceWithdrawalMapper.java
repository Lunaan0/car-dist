package com.ruoyi.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.DistFinanceWithdrawal;
import com.ruoyi.server.entity.vo.AppFinanceWithdrawalHistorySummaryVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Options;

@Mapper
public interface DistFinanceWithdrawalMapper extends BaseMapper<DistFinanceWithdrawal> {
    @Select("SELECT * FROM dist_finance_withdrawal WHERE id = #{id} FOR UPDATE")
    DistFinanceWithdrawal selectForPayoutUpdate(@Param("id") Long id);
    @Select("SELECT * FROM dist_finance_withdrawal WHERE payout_channel = 'wechat_transfer' "
        + "AND payout_status IN ('waiting_user_confirm', 'processing') ORDER BY id ASC LIMIT #{limit}")
    java.util.List<DistFinanceWithdrawal> selectWechatTransfersForReconcile(@Param("limit") int limit);
    /** 唯一键冲突后使用当前读取得已提交申请，避免可重复读快照返回空结果。 */
    @Select("SELECT * FROM dist_finance_withdrawal WHERE applicant_user_id = #{userId} "
        + "AND client_request_id = #{requestId} LIMIT 1 FOR UPDATE")
    DistFinanceWithdrawal selectByUserAndRequestForUpdate(@Param("userId") Long userId,
                                                           @Param("requestId") String requestId);

    /**
     * 只返回来源完全是本人 monthly_dividend 台账的提现单。提现主表没有收益分类字段，
     * 所以必须从分配明细（历史单据再回退 withdrawal_id）反查，不能按申请人简单混查。
     */
    @Select("""
        <script>
        SELECT w.*
        FROM dist_finance_withdrawal w
        WHERE w.applicant_user_id = #{agentId}
          AND (
            (
              EXISTS (
                SELECT 1 FROM dist_finance_withdrawal_item wi
                INNER JOIN dist_finance_ledger l ON l.id = wi.ledger_id
                WHERE wi.withdrawal_id = w.id
                  AND l.ledger_type = 'monthly_dividend'
                  AND l.beneficiary_user_id = #{agentId}
              )
              AND NOT EXISTS (
                SELECT 1 FROM dist_finance_withdrawal_item wi
                INNER JOIN dist_finance_ledger l ON l.id = wi.ledger_id
                WHERE wi.withdrawal_id = w.id
                  AND (l.ledger_type IS NULL OR l.ledger_type &lt;&gt; 'monthly_dividend'
                       OR l.beneficiary_user_id IS NULL OR l.beneficiary_user_id &lt;&gt; #{agentId})
              )
            )
            OR (
              NOT EXISTS (SELECT 1 FROM dist_finance_withdrawal_item wi WHERE wi.withdrawal_id = w.id)
              AND EXISTS (
                SELECT 1 FROM dist_finance_ledger l
                WHERE l.withdrawal_id = w.id
                  AND l.ledger_type = 'monthly_dividend'
                  AND l.beneficiary_user_id = #{agentId}
              )
              AND NOT EXISTS (
                SELECT 1 FROM dist_finance_ledger l
                WHERE l.withdrawal_id = w.id
                  AND (l.ledger_type IS NULL OR l.ledger_type &lt;&gt; 'monthly_dividend'
                       OR l.beneficiary_user_id IS NULL OR l.beneficiary_user_id &lt;&gt; #{agentId})
              )
            )
          )
          <choose>
            <when test="statusGroup == 'processing'">AND w.audit_status IN ('pending', 'approved')</when>
            <when test="statusGroup == 'paid'">AND w.audit_status = 'paid'</when>
            <when test="statusGroup == 'failed'">AND w.audit_status IN ('rejected', 'cancelled')</when>
          </choose>
        ORDER BY w.id DESC
        </script>
        """)
    IPage<DistFinanceWithdrawal> selectMonthlyDividendWithdrawalPage(
        Page<DistFinanceWithdrawal> page, @Param("agentId") Long agentId,
        @Param("statusGroup") String statusGroup);

    /**
     * 创建提现时使用当前读复查在途申请。候选台账锁释放后再检查，才能阻止两个并发部分提现
     * 在同一账号上同时通过“仅一笔在途”的业务约束。
     * 嵌套来源查询也需当前读；锁查询清理会话缓存，不能复用等待前的查询结果。
     */
    @Select("""
        <script>
        SELECT w.*
        FROM dist_finance_withdrawal w
        WHERE w.applicant_user_id = #{agentId}
          AND w.audit_status IN ('pending', 'approved')
          AND (
            (
              EXISTS (
                SELECT 1 FROM dist_finance_withdrawal_item wi
                INNER JOIN dist_finance_ledger l ON l.id = wi.ledger_id
                WHERE wi.withdrawal_id = w.id
                  AND l.ledger_type = 'monthly_dividend'
                  AND l.beneficiary_user_id = #{agentId}
                FOR UPDATE
              )
              AND NOT EXISTS (
                SELECT 1 FROM dist_finance_withdrawal_item wi
                INNER JOIN dist_finance_ledger l ON l.id = wi.ledger_id
                WHERE wi.withdrawal_id = w.id
                  AND (l.ledger_type IS NULL OR l.ledger_type &lt;&gt; 'monthly_dividend'
                       OR l.beneficiary_user_id IS NULL OR l.beneficiary_user_id &lt;&gt; #{agentId})
                FOR UPDATE
              )
            )
            OR (
              NOT EXISTS (SELECT 1 FROM dist_finance_withdrawal_item wi WHERE wi.withdrawal_id = w.id FOR UPDATE)
              AND EXISTS (
                SELECT 1 FROM dist_finance_ledger l
                WHERE l.withdrawal_id = w.id
                  AND l.ledger_type = 'monthly_dividend'
                  AND l.beneficiary_user_id = #{agentId}
                FOR UPDATE
              )
              AND NOT EXISTS (
                SELECT 1 FROM dist_finance_ledger l
                WHERE l.withdrawal_id = w.id
                  AND (l.ledger_type IS NULL OR l.ledger_type &lt;&gt; 'monthly_dividend'
                       OR l.beneficiary_user_id IS NULL OR l.beneficiary_user_id &lt;&gt; #{agentId})
                FOR UPDATE
              )
            )
          )
        ORDER BY w.id DESC
        LIMIT 1
        FOR UPDATE
        </script>
        """)
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    DistFinanceWithdrawal selectPendingMonthlyDividendWithdrawalForUpdate(@Param("agentId") Long agentId);

    /**
     * 个人推广奖励与区域分红共用银行卡，但申请、余额和记录必须按 referral_income 来源隔离。
     * 历史全额提现未生成 item 时，仍通过 ledger.withdrawal_id 兼容识别来源。
     */
    @Select("""
        <script>
        SELECT w.*
        FROM dist_finance_withdrawal w
        WHERE w.applicant_user_id = #{userId}
          AND (
            (
              EXISTS (
                SELECT 1 FROM dist_finance_withdrawal_item wi
                INNER JOIN dist_finance_ledger l ON l.id = wi.ledger_id
                WHERE wi.withdrawal_id = w.id
                  AND l.source_type = 'referral_income'
                  AND l.beneficiary_user_id = #{userId}
              )
              AND NOT EXISTS (
                SELECT 1 FROM dist_finance_withdrawal_item wi
                INNER JOIN dist_finance_ledger l ON l.id = wi.ledger_id
                WHERE wi.withdrawal_id = w.id
                  AND (l.source_type IS NULL OR (l.source_type &lt;&gt; 'referral_income' AND l.source_type &lt;&gt; 'settlement_tax')
                       OR l.beneficiary_user_id IS NULL OR l.beneficiary_user_id &lt;&gt; #{userId})
              )
            )
            OR (
              NOT EXISTS (SELECT 1 FROM dist_finance_withdrawal_item wi WHERE wi.withdrawal_id = w.id)
              AND EXISTS (
                SELECT 1 FROM dist_finance_ledger l
                WHERE l.withdrawal_id = w.id
                  AND l.source_type = 'referral_income'
                  AND l.beneficiary_user_id = #{userId}
              )
              AND NOT EXISTS (
                SELECT 1 FROM dist_finance_ledger l
                WHERE l.withdrawal_id = w.id
                  AND (l.source_type IS NULL OR (l.source_type &lt;&gt; 'referral_income' AND l.source_type &lt;&gt; 'settlement_tax')
                       OR l.beneficiary_user_id IS NULL OR l.beneficiary_user_id &lt;&gt; #{userId})
              )
            )
          )
          <choose>
            <when test="statusGroup == 'processing'">AND w.audit_status IN ('pending', 'approved')</when>
            <when test="statusGroup == 'paid'">AND w.audit_status = 'paid'</when>
            <when test="statusGroup == 'failed'">AND w.audit_status IN ('rejected', 'cancelled')</when>
          </choose>
        ORDER BY w.id DESC
        </script>
        """)
    IPage<DistFinanceWithdrawal> selectReferralIncomeWithdrawalPage(
        Page<DistFinanceWithdrawal> page, @Param("userId") Long userId,
        @Param("statusGroup") String statusGroup);

    /** 当前读同时覆盖嵌套来源且不复用会话缓存；区域分红在途申请不阻止个人推广钱包。 */
    @Select("""
        <script>
        SELECT w.*
        FROM dist_finance_withdrawal w
        WHERE w.applicant_user_id = #{userId}
          AND w.audit_status IN ('pending', 'approved')
          AND (
            (
              EXISTS (
                SELECT 1 FROM dist_finance_withdrawal_item wi
                INNER JOIN dist_finance_ledger l ON l.id = wi.ledger_id
                WHERE wi.withdrawal_id = w.id
                  AND l.source_type = 'referral_income'
                  AND l.beneficiary_user_id = #{userId}
                FOR UPDATE
              )
              AND NOT EXISTS (
                SELECT 1 FROM dist_finance_withdrawal_item wi
                INNER JOIN dist_finance_ledger l ON l.id = wi.ledger_id
                WHERE wi.withdrawal_id = w.id
                  AND (l.source_type IS NULL OR (l.source_type &lt;&gt; 'referral_income' AND l.source_type &lt;&gt; 'settlement_tax')
                       OR l.beneficiary_user_id IS NULL OR l.beneficiary_user_id &lt;&gt; #{userId})
                FOR UPDATE
              )
            )
            OR (
              NOT EXISTS (SELECT 1 FROM dist_finance_withdrawal_item wi WHERE wi.withdrawal_id = w.id FOR UPDATE)
              AND EXISTS (
                SELECT 1 FROM dist_finance_ledger l
                WHERE l.withdrawal_id = w.id
                  AND l.source_type = 'referral_income'
                  AND l.beneficiary_user_id = #{userId}
                FOR UPDATE
              )
              AND NOT EXISTS (
                SELECT 1 FROM dist_finance_ledger l
                WHERE l.withdrawal_id = w.id
                  AND (l.source_type IS NULL OR (l.source_type &lt;&gt; 'referral_income' AND l.source_type &lt;&gt; 'settlement_tax')
                       OR l.beneficiary_user_id IS NULL OR l.beneficiary_user_id &lt;&gt; #{userId})
                FOR UPDATE
              )
            )
          )
        ORDER BY w.id DESC
        LIMIT 1
        FOR UPDATE
        </script>
        """)
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    DistFinanceWithdrawal selectPendingReferralIncomeWithdrawalForUpdate(@Param("userId") Long userId);

    /** 门店统一佣金钱包提现历史，仅返回当前门店店长本人且全部明细属于门店现金钱包的申请。 */
    @Select("""
        <script>
        SELECT w.* FROM dist_finance_withdrawal w
        WHERE w.applicant_user_id = #{managerUserId}
          AND (
            (EXISTS (SELECT 1 FROM dist_finance_withdrawal_item wi INNER JOIN dist_finance_ledger l ON l.id = wi.ledger_id
                    WHERE wi.withdrawal_id = w.id AND l.store_id = #{storeId} AND l.beneficiary_user_id = #{managerUserId}
                      AND l.ledger_type IN ('commission', 'delivery_service_fee'))
             AND NOT EXISTS (SELECT 1 FROM dist_finance_withdrawal_item wi INNER JOIN dist_finance_ledger l ON l.id = wi.ledger_id
                    WHERE wi.withdrawal_id = w.id AND (l.store_id IS NULL OR l.store_id != #{storeId}
                      OR l.beneficiary_user_id IS NULL OR l.beneficiary_user_id != #{managerUserId}
                      OR l.ledger_type IS NULL OR l.ledger_type NOT IN ('commission', 'delivery_service_fee'))))
            OR
            (NOT EXISTS (SELECT 1 FROM dist_finance_withdrawal_item wi WHERE wi.withdrawal_id = w.id)
             AND EXISTS (SELECT 1 FROM dist_finance_ledger l WHERE l.withdrawal_id = w.id AND l.store_id = #{storeId}
                    AND l.beneficiary_user_id = #{managerUserId} AND l.ledger_type IN ('commission', 'delivery_service_fee'))
             AND NOT EXISTS (SELECT 1 FROM dist_finance_ledger l WHERE l.withdrawal_id = w.id AND (l.store_id IS NULL
                    OR l.store_id != #{storeId} OR l.beneficiary_user_id IS NULL OR l.beneficiary_user_id != #{managerUserId}
                    OR l.ledger_type IS NULL OR l.ledger_type NOT IN ('commission', 'delivery_service_fee'))))
          )
          <choose>
            <when test="statusGroup == 'processing'">AND w.audit_status IN ('pending', 'approved')</when>
            <when test="statusGroup == 'paid'">AND w.audit_status = 'paid'</when>
            <when test="statusGroup == 'failed'">AND w.audit_status IN ('rejected', 'cancelled')</when>
          </choose>
        ORDER BY w.create_time DESC, w.id DESC
        </script>
        """)
    IPage<DistFinanceWithdrawal> selectStoreWithdrawalPage(
        Page<DistFinanceWithdrawal> page, @Param("storeId") Long storeId,
        @Param("managerUserId") Long managerUserId, @Param("statusGroup") String statusGroup);

    /** 门店提现历史全量摘要，统计口径与分页列表一致。 */
    @Select("""
        SELECT COALESCE(SUM(CASE WHEN w.audit_status = 'paid' THEN w.apply_amount_cents ELSE 0 END), 0) AS paidAmountCents,
               COUNT(*) AS applicationCount,
               COALESCE(SUM(CASE WHEN w.audit_status IN ('pending', 'approved') THEN w.apply_amount_cents ELSE 0 END), 0) AS processingAmountCents
        FROM dist_finance_withdrawal w
        WHERE w.applicant_user_id = #{managerUserId}
          AND (
            (EXISTS (SELECT 1 FROM dist_finance_withdrawal_item wi INNER JOIN dist_finance_ledger l ON l.id = wi.ledger_id
                    WHERE wi.withdrawal_id = w.id AND l.store_id = #{storeId} AND l.beneficiary_user_id = #{managerUserId}
                      AND l.ledger_type IN ('commission', 'delivery_service_fee'))
             AND NOT EXISTS (SELECT 1 FROM dist_finance_withdrawal_item wi INNER JOIN dist_finance_ledger l ON l.id = wi.ledger_id
                    WHERE wi.withdrawal_id = w.id AND (l.store_id IS NULL OR l.store_id != #{storeId}
                      OR l.beneficiary_user_id IS NULL OR l.beneficiary_user_id != #{managerUserId}
                      OR l.ledger_type IS NULL OR l.ledger_type NOT IN ('commission', 'delivery_service_fee'))))
            OR
            (NOT EXISTS (SELECT 1 FROM dist_finance_withdrawal_item wi WHERE wi.withdrawal_id = w.id)
             AND EXISTS (SELECT 1 FROM dist_finance_ledger l WHERE l.withdrawal_id = w.id AND l.store_id = #{storeId}
                    AND l.beneficiary_user_id = #{managerUserId} AND l.ledger_type IN ('commission', 'delivery_service_fee'))
             AND NOT EXISTS (SELECT 1 FROM dist_finance_ledger l WHERE l.withdrawal_id = w.id AND (l.store_id IS NULL
                    OR l.store_id != #{storeId} OR l.beneficiary_user_id IS NULL OR l.beneficiary_user_id != #{managerUserId}
                    OR l.ledger_type IS NULL OR l.ledger_type NOT IN ('commission', 'delivery_service_fee'))))
          )
        """)
    AppFinanceWithdrawalHistorySummaryVO selectStoreWithdrawalSummary(
        @Param("storeId") Long storeId, @Param("managerUserId") Long managerUserId);
}
