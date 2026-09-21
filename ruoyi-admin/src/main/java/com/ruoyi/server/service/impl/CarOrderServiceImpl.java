package com.ruoyi.server.service.impl;

import com.ruoyi.server.support.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.CarModel;
import com.ruoyi.server.entity.domain.CarFinanceCase;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.domain.CarOrderRepaymentRecord;
import com.ruoyi.server.entity.domain.CarVariant;
import com.ruoyi.server.entity.domain.DistLoanSettlementCase;
import com.ruoyi.server.entity.vo.AppOrderRepaymentDetailVO;
import com.ruoyi.server.entity.vo.AppRepaymentOverviewVO;
import com.ruoyi.server.entity.vo.AppUserReminderSettingVO;
import com.ruoyi.server.entity.domain.CarOrderFlowLog;
import com.ruoyi.server.entity.vo.AppOrderFlowVO;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.PaymentType;
import com.ruoyi.server.mapper.CarModelMapper;
import com.ruoyi.server.mapper.CarFinanceCaseMapper;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.mapper.CarOrderRepaymentRecordMapper;
import com.ruoyi.server.mapper.CarOrderFlowLogMapper;
import com.ruoyi.server.mapper.CarVariantMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.mapper.DistLoanSettlementCaseMapper;
import com.ruoyi.server.service.ICarOrderService;
import com.ruoyi.server.service.IDistUserReminderSettingService;
import com.ruoyi.server.support.RepaymentReminderPolicy;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.system.service.ISysConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.time.LocalDate;

import static org.apache.commons.lang3.StringUtils.isNotBlank;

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
    private static final String FINANCE_CONTACT_NAME_KEY = "car.finance.contact-name";
    private static final String FINANCE_CONTACT_PHONE_KEY = "car.finance.contact-phone";

    private final CarOrderInfoMapper carOrderInfoMapper;
    private final CarFinanceCaseMapper carFinanceCaseMapper;
    private final CarOrderRepaymentRecordMapper carOrderRepaymentRecordMapper;
    private final CarOrderFlowLogMapper carOrderFlowLogMapper;
    private final CarVariantMapper carVariantMapper;
    private final CarModelMapper carModelMapper;
    private final DistLoanSettlementCaseMapper loanSettlementCaseMapper;
    private final IDistUserReminderSettingService reminderSettingService;
    private final ISysConfigService sysConfigService;
    private final RepaymentReminderPolicy repaymentReminderPolicy;

    @Override
    public AppOrderFlowVO getAppOrderFlow(Long distUserId, Long orderId) {
        if (distUserId == null) {
            throw new ServiceException("用户未登录");
        }
        CarOrder order = getById(orderId);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        if (!isCurrentUserOrder(order, distUserId)) {
            throw new ServiceException("无权查看该订单");
        }

        CarOrderInfo info = getOrderInfo(orderId);
        CarVariant variant = info != null && info.getVariantId() != null
            ? carVariantMapper.selectById(info.getVariantId()) : null;
        CarModel model = variant != null && variant.getModelId() != null
            ? carModelMapper.selectById(variant.getModelId()) : null;
        List<CarOrderFlowLog> logs = carOrderFlowLogMapper.selectList(
            new LambdaQueryWrapper<CarOrderFlowLog>()
                .eq(CarOrderFlowLog::getOrderId, orderId)
                .orderByAsc(CarOrderFlowLog::getStepCode)
                .orderByAsc(CarOrderFlowLog::getId)
        );

        return AppOrderFlowVO.builder()
            .orderId(order.getId())
            .orderNo(order.getOrderNo())
            .modelName(model != null ? model.getName() : null)
            .variantName(variant != null ? variant.getName() : null)
            .currentStep(info != null && info.getCurrentStep() != null ? info.getCurrentStep().getCode() : null)
            .estimatedFinishDays(info != null ? info.getEstimatedFinishDays() : null)
            .followerName(info != null ? info.getFollowerName() : null)
            .orderStatus(order.getOrderStatus() != null ? order.getOrderStatus().getCode() : null)
            .flowLogs(logs.stream().map(this::toFlowLogRaw).collect(Collectors.toList()))
            .build();
    }

    private AppOrderFlowVO.FlowLogRawVO toFlowLogRaw(CarOrderFlowLog log) {
        return AppOrderFlowVO.FlowLogRawVO.builder()
            .id(log.getId())
            .orderId(log.getOrderId())
            .stepCode(log.getStepCode() != null ? log.getStepCode().getCode() : null)
            .stepDesc(log.getStepDesc())
            .stepStatus(log.getStepStatus() != null ? log.getStepStatus().getCode() : null)
            .completedTime(log.getCompletedTime())
            .operatorId(log.getOperatorId())
            .operatorName(log.getOperatorName())
            .remark(log.getRemark())
            .createTime(log.getCreateTime())
            .build();
    }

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
        String paymentType = order.getPaymentType() != null ? order.getPaymentType().getValue() : null;
        if (!PAYMENT_TYPE_LOAN.equals(paymentType)) {
            throw new ServiceException("\u8be5\u8ba2\u5355\u4e0d\u662f\u8d37\u6b3e\u8ba2\u5355\uff0c\u65e0\u6708\u4f9b\u660e\u7ec6");
        }

        CarOrderInfo info = getOrderInfo(orderId);
        if (info == null) {
            throw new ServiceException("\u8ba2\u5355\u8d37\u6b3e\u4fe1\u606f\u4e0d\u5b58\u5728");
        }

        return buildRepaymentDetail(order, info);
    }

    /**
     * 面向已完成归属校验的业务员客户页查询贷款明细。
     *
     * <p>该入口不抛出订单不存在、非贷款或已取消异常，而是返回空值，便于生命周期聚合
     * 在混合全款/贷款及历史脏数据时跳过不可展示的订单。</p>
     */
    @Override
    public AppOrderRepaymentDetailVO getRepaymentDetailForCustomer(Long customerUserId, Long orderId) {
        if (customerUserId == null || orderId == null) {
            return null;
        }
        CarOrder order = getById(orderId);
        if (order == null || !isCurrentUserOrder(order, customerUserId)
            || CarOrderStatus.CANCELED.equals(order.getOrderStatus())) {
            return null;
        }
        String paymentType = order.getPaymentType() == null ? null : order.getPaymentType().getValue();
        if (!PAYMENT_TYPE_LOAN.equals(paymentType)) {
            return null;
        }
        CarOrderInfo info = getOrderInfo(orderId);
        return info == null ? null : buildRepaymentDetail(order, info);
    }

    /**
     * 默认月供入口只返回“可用于展示月供明细”的贷款订单。
     *
     * <p>用户最近一笔订单可能是全款订单，或者是历史测试数据导致缺少贷款快照；
     * 服务端在这里统一过滤，避免前端为了找可用订单而多次试错请求。</p>
     */
    @Override
    public AppOrderRepaymentDetailVO getCurrentRepaymentDetail(Long distUserId) {
        AppOrderRepaymentDetailVO nearest = getRepaymentOverview(distUserId).getNearestDueLoan();
        if (nearest == null) {
            throw new ServiceException("暂无还款中的有效贷款");
        }
        return nearest;
    }

    @Override
    public AppRepaymentOverviewVO getRepaymentOverview(Long distUserId) {
        if (distUserId == null) {
            throw new ServiceException("用户未登录");
        }
        List<CarOrder> orders = list(new LambdaQueryWrapper<CarOrder>()
            .and(wrapper -> wrapper
                .eq(CarOrder::getCustomerUserId, distUserId)
                .or()
                .eq(CarOrder::getUserId, distUserId))
            .eq(CarOrder::getOrderType, "new_car")
            .eq(CarOrder::getPaymentType, PaymentType.LOAN)
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .orderByDesc(CarOrder::getId));

        List<AppOrderRepaymentDetailVO> loans = orders.stream()
            .map(order -> {
                CarOrderInfo info = getOrderInfo(order.getId());
                return info == null ? null : buildRepaymentDetail(order, info);
            })
            .filter(this::isActiveRepayment)
            .sorted(Comparator
                .comparing(this::nextDueDate, Comparator.nullsLast(LocalDate::compareTo))
                .thenComparing(AppOrderRepaymentDetailVO::getOrderId, Comparator.nullsLast(Long::compareTo)))
            .collect(Collectors.toList());

        return AppRepaymentOverviewVO.builder()
            .activeLoanCount(loans.size())
            .nearestDueLoan(loans.isEmpty() ? null : loans.get(0))
            .loans(loans)
            .build();
    }

    private AppOrderRepaymentDetailVO buildRepaymentDetail(CarOrder order, CarOrderInfo info) {
        Long orderId = order.getId();
        List<CarOrderRepaymentRecord> records = listRepaymentRecords(orderId);
        CarFinanceCase financeCase = getFinanceCase(orderId);
        int totalPeriods = resolveTotalPeriods(info, financeCase);
        int paidPeriods = resolvePaidPeriods(info, records);
        int remainingPeriods = Math.max(totalPeriods - paidPeriods, 0);
        long loanAmountCents = resolveLoanAmountCents(info, financeCase);
        long monthlyPaymentCents = resolveMonthlyPaymentCents(info, financeCase);
        long remainingPrincipalCents = resolveRemainingPrincipal(info, loanAmountCents, monthlyPaymentCents, paidPeriods);
        long totalDiscountCents = records.stream().mapToLong(record -> safeLong(record.getDiscountCents())).sum();
        int discountedPeriods = (int) records.stream().filter(record -> safeLong(record.getDiscountCents()) > 0).count();
        CarVariant variant = info.getVariantId() != null ? carVariantMapper.selectById(info.getVariantId()) : null;
        CarModel model = variant != null && variant.getModelId() != null ? carModelMapper.selectById(variant.getModelId()) : null;
        String paymentType = order.getPaymentType() != null ? order.getPaymentType().getValue() : null;
        String repaymentStatus = resolveRepaymentStatus(info, financeCase, remainingPeriods);
        String repaymentRecipientType = financeCase == null || !isNotBlank(financeCase.getRepaymentRecipientType())
            ? "bank" : financeCase.getRepaymentRecipientType();
        AppUserReminderSettingVO setting = reminderSettingService.getReminderSetting(resolveOwnerUserId(order));
        AppOrderRepaymentDetailVO.NextRepaymentVO nextRepayment = buildNextRepayment(records);
        DistLoanSettlementCase settlementCase = getProcessingSettlementCase(orderId);

        return AppOrderRepaymentDetailVO.builder()
            .orderId(order.getId())
            .orderNo(order.getOrderNo())
            .modelName(model != null ? model.getName() : null)
            .variantName(variant != null ? variant.getName() : null)
            .paymentType(paymentType)
            .repaymentRecipientType(repaymentRecipientType)
            .repaymentBank(financeCase != null && isNotBlank(financeCase.getInstitutionName())
                ? financeCase.getInstitutionName() : info.getRepaymentBank())
            .loanAmountCents(loanAmountCents)
            .monthlyPaymentCents(monthlyPaymentCents)
            .totalPeriods(totalPeriods)
            .paidPeriods(paidPeriods)
            .remainingPeriods(remainingPeriods)
            .remainingPrincipalCents(remainingPrincipalCents)
            .repaymentStatus(repaymentStatus)
            .nextRepayment(nextRepayment)
            .reminder(repaymentReminderPolicy.build(nextRepayment, setting, settlementCase,
                LocalDate.now(), repaymentRecipientType))
            .repaymentGuide(buildRepaymentGuide(financeCase, info))
            .discountSummary(buildDiscountSummary(totalDiscountCents, discountedPeriods))
            .progressList(buildProgressList(totalPeriods, records))
            .recentRecords(buildRecentRecords(records))
            .build();
    }

    private CarOrderInfo getOrderInfo(Long orderId) {
        return carOrderInfoMapper.selectOne(new LambdaQueryWrapper<CarOrderInfo>()
            .eq(CarOrderInfo::getOrderId, orderId)
            .last("limit 1"));
    }

    /**
     * 月供展示优先使用已审批/放款的金融档案，避免订单下单快照在金融审批后仍保留预估金额。
     */
    private CarFinanceCase getFinanceCase(Long orderId) {
        return carFinanceCaseMapper.selectOne(new LambdaQueryWrapper<CarFinanceCase>()
            .eq(CarFinanceCase::getOrderId, orderId)
            .orderByDesc(CarFinanceCase::getId)
            .last("limit 1"));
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
            .discountedPeriods(discountedPeriods)
            .build();
    }

    private List<AppOrderRepaymentDetailVO.ProgressItemVO> buildProgressList(int totalPeriods, List<CarOrderRepaymentRecord> records) {
        Map<Integer, CarOrderRepaymentRecord> recordMap = records.stream()
            .filter(record -> record.getPeriodNo() != null)
            .collect(Collectors.toMap(CarOrderRepaymentRecord::getPeriodNo, Function.identity(), (left, right) -> left));

        return IntStream.rangeClosed(1, totalPeriods)
            .mapToObj(periodNo -> {
                CarOrderRepaymentRecord record = recordMap.get(periodNo);
                String status = effectiveRecordStatus(record);
                long discountCents = record != null ? safeLong(record.getDiscountCents()) : 0L;
                long dueAmountCents = record != null ? safeLong(record.getDueAmountCents()) : 0L;
                return AppOrderRepaymentDetailVO.ProgressItemVO.builder()
                    .periodNo(periodNo)
                    .status(status)
                    .discounted(discountCents > 0)
                    .dueDate(record != null ? record.getDueDate() : null)
                    .dueAmountCents(dueAmountCents)
                    .companyPaymentCents(Math.min(dueAmountCents, discountCents))
                    .ownerPaymentCents(Math.max(0L, dueAmountCents - discountCents))
                    .build();
            })
            .collect(Collectors.toList());
    }

    private List<AppOrderRepaymentDetailVO.RecentRecordVO> buildRecentRecords(List<CarOrderRepaymentRecord> records) {
        return records.stream()
            .skip(Math.max(0, records.size() - RECENT_RECORD_LIMIT))
            .limit(RECENT_RECORD_LIMIT)
            .map(record -> {
                long dueAmountCents = safeLong(record.getDueAmountCents());
                long discountCents = safeLong(record.getDiscountCents());
                return AppOrderRepaymentDetailVO.RecentRecordVO.builder()
                    .id(record.getId())
                    .periodNo(record.getPeriodNo())
                    .dueDate(record.getDueDate())
                    .dueAmountCents(dueAmountCents)
                    .discountCents(discountCents)
                    .actualPaidCents(record.getActualPaidCents())
                    .paidTime(record.getPaidTime())
                    .status(effectiveRecordStatus(record))
                    .build();
            })
            .collect(Collectors.toList());
    }

    private int resolveTotalPeriods(CarOrderInfo info, CarFinanceCase financeCase) {
        if (financeCase != null && financeCase.getTotalPeriods() != null && financeCase.getTotalPeriods() > 0) {
            return financeCase.getTotalPeriods();
        }
        return safeInt(info.getLoanYears()) * 12;
    }

    private long resolveLoanAmountCents(CarOrderInfo info, CarFinanceCase financeCase) {
        if (financeCase != null && financeCase.getFundedAmountCents() != null) {
            return financeCase.getFundedAmountCents();
        }
        if (financeCase != null && financeCase.getApprovedAmountCents() != null) {
            return financeCase.getApprovedAmountCents();
        }
        return safeLong(info.getLoanAmountCents());
    }

    private long resolveMonthlyPaymentCents(CarOrderInfo info, CarFinanceCase financeCase) {
        if (financeCase != null && financeCase.getMonthlyPaymentCents() != null) {
            return financeCase.getMonthlyPaymentCents();
        }
        return safeLong(info.getMonthlyPaymentCents());
    }

    private String resolveRepaymentStatus(CarOrderInfo info, CarFinanceCase financeCase, int remainingPeriods) {
        if (financeCase != null && isNotBlank(financeCase.getStatus())) {
            return financeCase.getStatus();
        }
        if (isNotBlank(info.getRepaymentStatus())) {
            return info.getRepaymentStatus();
        }
        return remainingPeriods <= 0 ? "settled" : "repaying";
    }

    /** 里程碑结清工单在金融付款确认前优先于普通月供到期提醒。 */
    private DistLoanSettlementCase getProcessingSettlementCase(Long orderId) {
        return loanSettlementCaseMapper.selectOne(new LambdaQueryWrapper<DistLoanSettlementCase>()
            .eq(DistLoanSettlementCase::getLoanOrderId, orderId)
            .in(DistLoanSettlementCase::getSettlementStatus, "pending_quote", "quoted")
            .orderByDesc(DistLoanSettlementCase::getId)
            .last("limit 1"), false);
    }

    private AppOrderRepaymentDetailVO.NextRepaymentVO buildNextRepayment(List<CarOrderRepaymentRecord> records) {
        CarOrderRepaymentRecord next = records.stream()
            .filter(record -> !STATUS_PAID.equals(record.getStatus()) && !"closed".equals(record.getStatus()))
            .min(Comparator
                .comparing(CarOrderRepaymentRecord::getDueDate, Comparator.nullsLast(LocalDate::compareTo))
                .thenComparing(CarOrderRepaymentRecord::getPeriodNo, Comparator.nullsLast(Integer::compareTo)))
            .orElse(null);
        if (next == null) return null;
        long dueAmount = safeLong(next.getDueAmountCents());
        long companyPayment = Math.min(dueAmount, safeLong(next.getDiscountCents()));
        String status = effectiveRecordStatus(next);
        if (!STATUS_PAID.equals(status) && companyPayment >= dueAmount && dueAmount > 0L) {
            status = "company_payment_processing";
        }
        return AppOrderRepaymentDetailVO.NextRepaymentVO.builder()
            .repaymentRecordId(next.getId())
            .periodNo(next.getPeriodNo())
            .dueDate(next.getDueDate())
            .dueAmountCents(dueAmount)
            .companyPaymentCents(companyPayment)
            .ownerPaymentCents(Math.max(0L, dueAmount - companyPayment))
            .status(status)
            .build();
    }

    private AppOrderRepaymentDetailVO.RepaymentGuideVO buildRepaymentGuide(CarFinanceCase financeCase,
                                                                            CarOrderInfo info) {
        String institution = financeCase != null && isNotBlank(financeCase.getInstitutionName())
            ? financeCase.getInstitutionName() : info.getRepaymentBank();
        String contactName = blankToNull(sysConfigService.selectConfigByKey(FINANCE_CONTACT_NAME_KEY));
        String contactPhone = blankToNull(sysConfigService.selectConfigByKey(FINANCE_CONTACT_PHONE_KEY));
        return AppOrderRepaymentDetailVO.RepaymentGuideVO.builder()
            .mode(financeCase != null && "company".equals(financeCase.getRepaymentRecipientType()) ? "COMPANY" : "BANK")
            .canPayInApp(false)
            .institutionName(institution)
            .financeContactName(contactName == null ? "金融部" : contactName)
            .financeContactPhone(contactPhone)
            .description(financeCase != null && "company".equals(financeCase.getRepaymentRecipientType())
                ? "请按公司约定方式完成月供；APP不收取月供，到账结果由金融部登记。"
                : "请通过贷款银行约定的还款账户或扣款方式还款；APP不收取月供。")
            .build();
    }

    private boolean isActiveRepayment(AppOrderRepaymentDetailVO detail) {
        if (detail == null || detail.getRemainingPeriods() == null || detail.getRemainingPeriods() <= 0) {
            return false;
        }
        boolean settlementProcessing = detail.getReminder() != null
            && "settlement_processing".equals(detail.getReminder().getCode());
        if (detail.getNextRepayment() == null && !settlementProcessing) return false;
        return !"settled".equalsIgnoreCase(detail.getRepaymentStatus());
    }

    private LocalDate nextDueDate(AppOrderRepaymentDetailVO detail) {
        return detail.getNextRepayment() == null ? null : detail.getNextRepayment().getDueDate();
    }

    private Long resolveOwnerUserId(CarOrder order) {
        return order.getCustomerUserId() != null ? order.getCustomerUserId() : order.getUserId();
    }

    private String effectiveRecordStatus(CarOrderRepaymentRecord record) {
        if (record == null) return STATUS_UNPAID;
        if (STATUS_PAID.equals(record.getStatus())) return STATUS_PAID;
        if ("closed".equals(record.getStatus())) return "closed";
        return isNotBlank(record.getStatus()) ? record.getStatus() : STATUS_UNPAID;
    }

    private String blankToNull(String value) {
        return isNotBlank(value) ? value.trim() : null;
    }

    private long safeLong(Long value) {
        return value != null ? value : 0L;
    }

    private int safeInt(Integer value) {
        return value != null ? value : 0;
    }

}
