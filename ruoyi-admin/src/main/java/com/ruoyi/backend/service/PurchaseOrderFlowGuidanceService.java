package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.enums.PaymentType;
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
    public static final String ACTION_DELIVERY_PREPARATION = "DELIVERY_PREPARATION";
    public static final String ACTION_NONE = "NONE";

    public Guidance resolve(CarOrder order, CarOrderInfo info) {
        if (order == null || info == null || order.getDeliveredTime() != null) {
            return new Guidance(ACTION_NONE, order == null ? "订单信息不完整" : "订单已完成交付",
                "NONE", null, null, List.of());
        }
        List<String> missing = missingFinalFeeItems(info);

        /*
         * 贷款审批和费用采集在后台可以并行，但面向订单当前进度只能有一个主责任方。
         * 放款会改变贷款本金和车主自付金额，因此在放款事实成立前，不能引导车主进入费用确认或付款。
         */
        String repaymentStatus = info.getRepaymentStatus();
        // 历史订单的还款状态可能尚未回填。空值不能传入 List.of 生成的不可变列表做 contains 判断，
        // 否则会抛出空指针异常；同时按未放款处理，避免在贷款资金未明确到账时错误放行后续费用流程。
        if (PaymentType.LOAN.equals(order.getPaymentType())
            && (repaymentStatus == null || !List.of("funded", "repaying", "settled").contains(repaymentStatus))) {
            return new Guidance(ACTION_FINANCE_PROCESSING, "等待金融部完成贷款审核及银行放款",
                "FINANCE", "DistFinanceCase", null, missing);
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
        if (PurchaseFeeFinalizationService.STATUS_BACKEND_CONFIRMATION_REQUIRED.equals(feeStatus)
            || PurchaseFeeFinalizationService.STATUS_COLLECTING.equals(feeStatus)) {
            return new Guidance(ACTION_BACKEND_FINAL_FEES,
                "五项最终费用已齐，等待订单经办人复核并提交车主确认",
                "ORDER_OPERATOR", "CarOrderAdmin", "fees", List.of());
        }
        if (PurchaseFeeFinalizationService.STATUS_OWNER_CONFIRMATION_REQUIRED.equals(feeStatus)) {
            return new Guidance(ACTION_OWNER_CONFIRM_FINAL_FEES, "等待车主确认最终落地费用",
                "OWNER", null, null, List.of());
        }
        if (PurchaseFeeFinalizationService.STATUS_CONFIRMED.equals(feeStatus)
            && order.getFinalPaymentPaidTime() == null) {
            return new Guidance(ACTION_OWNER_PAY_FINAL,
                "最终费用已确认，等待车主支付尾款或首付差额",
                "OWNER", null, null, List.of());
        }
        return new Guidance(ACTION_DELIVERY_PREPARATION, "尾款已到账，等待交车前手续完成",
            "STORE", "CarOrderAdmin", "delivery", List.of());
    }

    public List<String> missingFinalFeeItems(CarOrderInfo info) {
        if (info == null) {
            return List.of("费用快照");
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
