package com.ruoyi.server.service;

import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.enums.PaymentType;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 根据订单和费用快照生成前端可直接使用的下一步动作。
 *
 * <p>该服务只解释已经持久化的业务事实，不修改订单状态。PC、牌证端和车主端共享同一结论，
 * 避免各端分别用 {@code purchaseStage}、费用字段和尾款时间拼接出互相矛盾的入口。</p>
 */
@Service
public class PurchaseOrderFlowGuidanceService {

    public static final String ACTION_FINANCE_PROCESSING = "FINANCE_PROCESSING";
    public static final String ACTION_LICENSE_ACTUAL_FEES = "LICENSE_ACTUAL_FEES";
    public static final String ACTION_INSURANCE_ACTUAL_FEE = "INSURANCE_ACTUAL_FEE";
    public static final String ACTION_BACKEND_FINAL_FEES = "BACKEND_FINAL_FEES";
    public static final String ACTION_OWNER_CONFIRM_FINAL_FEES = "OWNER_CONFIRM_FINAL_FEES";
    public static final String ACTION_OWNER_PAY_FINAL = "OWNER_PAY_FINAL";
    public static final String ACTION_OWNER_SIGN_CONTRACT = "OWNER_SIGN_CONTRACT";
    public static final String ACTION_BACKEND_CONTRACT_FEES = "BACKEND_CONTRACT_FEES";
    public static final String ACTION_OWNER_CONFIRM_CONTRACT_FEES = "OWNER_CONFIRM_CONTRACT_FEES";
    public static final String ACTION_DELIVERY_PREPARATION = "DELIVERY_PREPARATION";
    public static final String ACTION_NONE = "NONE";

    public Guidance resolve(CarOrder order, CarOrderInfo info) {
        if (order == null || info == null) {
            return new Guidance(ACTION_NONE, order == null ? "订单信息不完整" : "订单已完成交付",
                "NONE", null, null, List.of());
        }
        if (order.getDeliveredTime() != null) {
            return new Guidance(ACTION_NONE, "订单已完成交付", "NONE", null, null, List.of());
        }
        boolean confirmedContractQuote = PurchaseFeeFinalizationService.hasConfirmedContractQuote(info);
        List<String> missing = confirmedContractQuote ? List.of() : missingFinalFeeItems(info);

        if (Integer.valueOf(2).equals(info.getContractFeeFlowVersion())
            && order.getContractSignedTime() == null) {
            if (order.getHandlerSysUserId() == null || "pending_claim".equals(info.getContractFeeStatus())) {
                return new Guidance(ACTION_BACKEND_CONTRACT_FEES, "等待订单经办人领取并设置五项签约报价",
                    "ORDER_OPERATOR", "CarOrderAdmin", "contractFees", List.of());
            }
            if (!"confirmed".equals(info.getContractFeeStatus())) {
                return new Guidance(ACTION_OWNER_CONFIRM_CONTRACT_FEES,
                    "等待车主支付定金后确认五项签约报价", "OWNER", null, null, List.of());
            }
            return new Guidance(ACTION_OWNER_SIGN_CONTRACT, "签约报价已确认，等待车主签署购车合同",
                "OWNER", null, null, List.of());
        }

        if (PaymentType.FREE_CAR.equals(order.getPaymentType()) && order.getContractSignedTime() == null) {
            return new Guidance(ACTION_OWNER_SIGN_CONTRACT, "免费车免定金，请先完成企宗购车合同签署",
                "OWNER", null, null, missing);
        }

        String repaymentStatus = info.getRepaymentStatus();
        boolean loanOrder = PaymentType.LOAN.equals(order.getPaymentType());
        boolean financeApproved = repaymentStatus != null
            && List.of("approved", "funding_in_progress", "funded", "repaying", "settled")
                .contains(repaymentStatus);
        boolean financeFunded = repaymentStatus != null
            && List.of("funded", "repaying", "settled").contains(repaymentStatus);
        if (loanOrder && !financeApproved) {
            return new Guidance(ACTION_FINANCE_PROCESSING, "等待金融部完成贷款审批",
                "FINANCE", "DistFinanceCase", null, missing);
        }
        if (confirmedContractQuote && order.getFinalPaymentPaidTime() == null) {
            return new Guidance(ACTION_OWNER_PAY_FINAL,
                "签约时确认的五项费用已锁定，等待车主支付尾款或首付差额",
                "OWNER", null, null, List.of());
        }
        if (!missing.isEmpty()) {
            if (info.getConfirmedPurchaseTaxCents() == null || info.getConfirmedLicenseFeeCents() == null) {
                List<String> licenseMissing = new ArrayList<>();
                if (info.getConfirmedPurchaseTaxCents() == null) licenseMissing.add("购置税");
                if (info.getConfirmedLicenseFeeCents() == null) licenseMissing.add("上牌服务费");
                return new Guidance(ACTION_LICENSE_ACTUAL_FEES,
                    "等待牌证部登记" + String.join("、", licenseMissing),
                    "LICENSE", "CarOrderLicense", "fees", missing);
            }
            if (info.getConfirmedInsuranceCents() == null) {
                return new Guidance(ACTION_INSURANCE_ACTUAL_FEE, "等待保险部登记保险费实额",
                    "INSURANCE", "CarInsurance", null, missing);
            }
            return new Guidance(ACTION_BACKEND_FINAL_FEES,
                "等待订单经办人补充" + String.join("、", missing),
                "ORDER_OPERATOR", "CarOrderAdmin", "fees", missing);
        }
        String feeStatus = info.getFeeAdjustmentStatus();
        if (!confirmedContractQuote && (PurchaseFeeFinalizationService.STATUS_BACKEND_CONFIRMATION_REQUIRED.equals(feeStatus)
            || PurchaseFeeFinalizationService.STATUS_COLLECTING.equals(feeStatus))) {
            return new Guidance(ACTION_BACKEND_FINAL_FEES,
                "五项最终费用已齐，等待订单经办人复核并提交车主确认",
                "ORDER_OPERATOR", "CarOrderAdmin", "fees", List.of());
        }
        if (!confirmedContractQuote && PurchaseFeeFinalizationService.STATUS_OWNER_CONFIRMATION_REQUIRED.equals(feeStatus)) {
            return new Guidance(ACTION_OWNER_CONFIRM_FINAL_FEES, "等待车主确认最终落地费用",
                "OWNER", null, null, List.of());
        }
        if (PurchaseFeeFinalizationService.isFinalFeeConfirmed(info)
            && order.getFinalPaymentPaidTime() == null) {
            return new Guidance(ACTION_OWNER_PAY_FINAL,
                "最终费用已确认，等待车主支付尾款或首付差额",
                "OWNER", null, null, List.of());
        }
        if (loanOrder && order.getFinalPaymentPaidTime() != null && !financeFunded) {
            return new Guidance(ACTION_FINANCE_PROCESSING, "首付已到账，等待金融部完成银行放款",
                "FINANCE", "DistFinanceCase", null, List.of());
        }
        return new Guidance(ACTION_DELIVERY_PREPARATION, "尾款已到账，等待交车前手续完成",
            "STORE", "CarOrderAdmin", "delivery", List.of());
    }

    public List<String> missingFinalFeeItems(CarOrderInfo info) {
        if (info == null) {
            return List.of("费用快照");
        }
        if (PurchaseFeeFinalizationService.hasConfirmedContractQuote(info)) {
            return List.of();
        }
        List<String> missing = new ArrayList<>();
        if (info.getCustomerServiceFeeCents() == null) missing.add("客户服务费");
        if (info.getGpsFeeCents() == null) missing.add("GPS费");
        if (info.getConfirmedPurchaseTaxCents() == null) missing.add("购置税");
        if (info.getConfirmedInsuranceCents() == null) missing.add("保险费");
        if (info.getConfirmedLicenseFeeCents() == null) missing.add("上牌服务费");
        return List.copyOf(missing);
    }

    public record Guidance(String nextAction, String blockingReason, String responsibleParty,
                           String targetRoute, String targetTab, List<String> missingFinalFeeItems) {
    }
}
