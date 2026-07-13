package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarOrderRepaymentRecord;
import com.ruoyi.backend.entity.vo.AppOrderRepaymentDetailVO;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.CarOrderRepaymentRecordMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.service.ICarOrderService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * App 贷款订单还款明细聚合服务。
 *
 * <p>订单主表保存订单归属，订单信息表保存下单时固化的金融快照，还款记录表保存逐期履约事实。
 * 查询时以还款记录为优先来源，并为历史订单中尚未补齐的汇总字段提供兼容回退。</p>
 *
 * @author author
 * @since 2026-07-01
 */
@Service
@RequiredArgsConstructor
public class CarOrderServiceImpl extends ServiceImpl<DistOrderMapper, CarOrder> implements ICarOrderService {

    private static final String PAYMENT_TYPE_LOAN = "loan";
    private static final String STATUS_PAID = "paid";
    private static final String STATUS_UNPAID = "unpaid";
    private static final String STATUS_OVERDUE = "overdue";
    private static final int RECENT_RECORD_LIMIT = 12;

    private final CarOrderInfoMapper carOrderInfoMapper;
    private final CarOrderRepaymentRecordMapper carOrderRepaymentRecordMapper;

    /**
     * 组装 App 端还款明细，并在进入数据聚合前完成身份、订单归属及贷款类型校验。
     *
     * <p>贷款期数取订单快照，避免配置变动影响已签约订单；已还期数和剩余本金优先使用订单快照中的汇总值，
     * 对旧数据则根据逐期还款记录推导，保证新旧订单均可查询。</p>
     */
    @Override
    public AppOrderRepaymentDetailVO getRepaymentDetail(Long distUserId, Long orderId) {
        if (distUserId == null) {
            throw new ServiceException("\u7528\u6237\u672a\u767b\u5f55");
        }

        CarOrder order = getById(orderId);
        if (order == null) {
            throw new ServiceException("\u8ba2\u5355\u4e0d\u5b58\u5728");
        }
        if (!isCurrentUserOrder(order, distUserId)) {
            throw new ServiceException("\u65e0\u6743\u67e5\u770b\u8be5\u8ba2\u5355");
        }
        if (!PAYMENT_TYPE_LOAN.equals(order.getPaymentType())) {
            throw new ServiceException("\u8be5\u8ba2\u5355\u4e0d\u662f\u8d37\u6b3e\u8ba2\u5355\uff0c\u65e0\u6708\u4f9b\u660e\u7ec6");
        }

        CarOrderInfo info = carOrderInfoMapper.selectOne(new LambdaQueryWrapper<CarOrderInfo>()
            .eq(CarOrderInfo::getOrderId, orderId)
            .last("limit 1"));
        if (info == null) {
            throw new ServiceException("\u8ba2\u5355\u8d37\u6b3e\u4fe1\u606f\u4e0d\u5b58\u5728");
        }

        List<CarOrderRepaymentRecord> records = listRepaymentRecords(orderId);
        int totalPeriods = safeInt(info.getLoanYears()) * 12;
        int paidPeriods = resolvePaidPeriods(info, records);
        int remainingPeriods = Math.max(totalPeriods - paidPeriods, 0);
        long loanAmountCents = safeLong(info.getLoanAmountCents());
        long monthlyPaymentCents = safeLong(info.getMonthlyPaymentCents());
        long remainingPrincipalCents = resolveRemainingPrincipal(info, loanAmountCents, monthlyPaymentCents, paidPeriods);
        long totalDiscountCents = records.stream().mapToLong(record -> safeLong(record.getDiscountCents())).sum();
        int discountedPeriods = (int) records.stream().filter(record -> safeLong(record.getDiscountCents()) > 0).count();

        return AppOrderRepaymentDetailVO.builder()
            .orderId(order.getId())
            .orderNo(order.getOrderNo())
            .repaymentBank(info.getRepaymentBank())
            .loanAmountCents(loanAmountCents)
            .loanAmountText(formatCurrency(loanAmountCents))
            .monthlyPaymentCents(monthlyPaymentCents)
            .monthlyPaymentText(formatCurrency(monthlyPaymentCents))
            .totalPeriods(totalPeriods)
            .paidPeriods(paidPeriods)
            .remainingPeriods(remainingPeriods)
            .remainingPrincipalCents(remainingPrincipalCents)
            .remainingPrincipalText(formatCurrency(remainingPrincipalCents))
            .repaymentStatus(resolveRepaymentStatus(info, remainingPeriods))
            .repaymentStatusText(resolveRepaymentStatusText(resolveRepaymentStatus(info, remainingPeriods)))
            .discountSummary(buildDiscountSummary(totalDiscountCents, discountedPeriods))
            .progressList(buildProgressList(totalPeriods, records))
            .recentRecords(buildRecentRecords(records))
            .build();
    }

    /**
     * App 端仅允许订单下单人或实际购车人访问。历史订单未写入购车人时，仍可通过下单人字段访问。
     */
    private boolean isCurrentUserOrder(CarOrder order, Long distUserId) {
        return distUserId.equals(order.getCustomerUserId()) || distUserId.equals(order.getUserId());
    }

    private List<CarOrderRepaymentRecord> listRepaymentRecords(Long orderId) {
        List<CarOrderRepaymentRecord> records = carOrderRepaymentRecordMapper.selectList(
            new LambdaQueryWrapper<CarOrderRepaymentRecord>()
                .eq(CarOrderRepaymentRecord::getOrderId, orderId)
                .orderByAsc(CarOrderRepaymentRecord::getPeriodNo)
        );
        return records != null ? records : Collections.emptyList();
    }

    /**
     * 新订单使用持久化的已还期数；旧订单没有该汇总字段时，以状态为已还款的逐期记录计数。
     */
    private int resolvePaidPeriods(CarOrderInfo info, List<CarOrderRepaymentRecord> records) {
        if (info.getPaidPeriods() != null) {
            return info.getPaidPeriods();
        }
        return (int) records.stream()
            .filter(record -> STATUS_PAID.equals(record.getStatus()))
            .count();
    }

    /**
     * 新订单使用金融侧同步的剩余本金。缺少该字段的历史数据按“贷款本金 - 月供 * 已还期数”估算，
     * 结果下限为零以消除历史数据中期数超出贷款期限时的负数。
     */
    private long resolveRemainingPrincipal(CarOrderInfo info, long loanAmountCents, long monthlyPaymentCents, int paidPeriods) {
        if (info.getRemainingPrincipalCents() != null) {
            return info.getRemainingPrincipalCents();
        }
        return Math.max(loanAmountCents - monthlyPaymentCents * paidPeriods, 0L);
    }

    private AppOrderRepaymentDetailVO.DiscountSummaryVO buildDiscountSummary(long totalDiscountCents, int discountedPeriods) {
        return AppOrderRepaymentDetailVO.DiscountSummaryVO.builder()
            .totalDiscountCents(totalDiscountCents)
            .totalDiscountText(formatCurrency(totalDiscountCents))
            .discountedPeriods(discountedPeriods)
            .tipText(null)
            .build();
    }

    private List<AppOrderRepaymentDetailVO.ProgressItemVO> buildProgressList(int totalPeriods, List<CarOrderRepaymentRecord> records) {
        Map<Integer, CarOrderRepaymentRecord> recordMap = records.stream()
            .filter(record -> record.getPeriodNo() != null)
            .collect(Collectors.toMap(CarOrderRepaymentRecord::getPeriodNo, Function.identity(), (left, right) -> left));

        return IntStream.rangeClosed(1, totalPeriods)
            .mapToObj(periodNo -> {
                CarOrderRepaymentRecord record = recordMap.get(periodNo);
                String status = record != null && hasText(record.getStatus()) ? record.getStatus() : STATUS_UNPAID;
                long discountCents = record != null ? safeLong(record.getDiscountCents()) : 0L;
                return AppOrderRepaymentDetailVO.ProgressItemVO.builder()
                    .periodNo(periodNo)
                    .status(status)
                    .statusText(resolvePeriodStatusText(status))
                    .discounted(discountCents > 0)
                    .build();
            })
            .collect(Collectors.toList());
    }

    private List<AppOrderRepaymentDetailVO.RecentRecordVO> buildRecentRecords(List<CarOrderRepaymentRecord> records) {
        return records.stream()
            .limit(RECENT_RECORD_LIMIT)
            .map(record -> {
                long dueAmountCents = safeLong(record.getDueAmountCents());
                long discountCents = safeLong(record.getDiscountCents());
                return AppOrderRepaymentDetailVO.RecentRecordVO.builder()
                    .periodNo(record.getPeriodNo())
                    .dueDate(record.getDueDate())
                    .dueDateText(formatDate(record.getDueDate()))
                    .dueAmountCents(dueAmountCents)
                    .dueAmountText(formatCurrency(dueAmountCents))
                    .discountCents(discountCents)
                    .discountText(formatCurrency(discountCents))
                    .paidTime(record.getPaidTime())
                    .status(record.getStatus())
                    .statusText(resolveRecentStatusText(record.getStatus(), discountCents))
                    .build();
            })
            .collect(Collectors.toList());
    }

    private String resolveRepaymentStatus(CarOrderInfo info, int remainingPeriods) {
        if (hasText(info.getRepaymentStatus())) {
            return info.getRepaymentStatus();
        }
        return remainingPeriods <= 0 ? "settled" : "repaying";
    }

    private String resolveRepaymentStatusText(String status) {
        if ("settled".equals(status)) {
            return "\u5df2\u7ed3\u6e05";
        }
        if (STATUS_OVERDUE.equals(status)) {
            return "\u5df2\u903e\u671f";
        }
        return "\u8fd8\u6b3e\u4e2d";
    }

    private String resolvePeriodStatusText(String status) {
        if (STATUS_PAID.equals(status)) {
            return "\u5df2\u8fd8\u6b3e";
        }
        if (STATUS_OVERDUE.equals(status)) {
            return "\u5df2\u903e\u671f";
        }
        return "\u5f85\u8fd8\u6b3e";
    }

    private String resolveRecentStatusText(String status, long discountCents) {
        if (discountCents > 0 && STATUS_PAID.equals(status)) {
            return "\u8f6c\u4ecb\u7ecd\u5956\u52b1\u62b5\u6263";
        }
        if (discountCents > 0 && STATUS_UNPAID.equals(status)) {
            return "\u5f85\u62b5\u6263";
        }
        if (STATUS_PAID.equals(status)) {
            return "\u94f6\u884c\u81ea\u52a8\u6263\u6b3e";
        }
        if (STATUS_OVERDUE.equals(status)) {
            return "\u5df2\u903e\u671f";
        }
        return "\u5f85\u8fd8\u6b3e";
    }

    private String formatCurrency(long cents) {
        BigDecimal yuan = BigDecimal.valueOf(cents)
            .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
            .stripTrailingZeros();
        DecimalFormat format = new DecimalFormat("#,##0.##");
        return "\u00a5" + format.format(yuan);
    }

    private String formatDate(LocalDate date) {
        if (date == null) {
            return "";
        }
        return date.getYear() + "\u5e74" + date.getMonthValue() + "\u6708" + date.getDayOfMonth() + "\u65e5";
    }

    private long safeLong(Long value) {
        return value != null ? value : 0L;
    }

    private int safeInt(Integer value) {
        return value != null ? value : 0;
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
