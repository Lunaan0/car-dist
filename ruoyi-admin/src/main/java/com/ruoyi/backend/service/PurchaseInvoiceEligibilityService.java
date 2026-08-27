package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.CarFinanceCase;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.vo.PurchaseInvoiceEligibilityVO;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.PaymentType;
import com.ruoyi.backend.mapper.CarFinanceCaseMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Set;

/** 购车发票唯一业务门禁，供档案上传和牌证资料登记共同复用。 */
@Service
@RequiredArgsConstructor
public class PurchaseInvoiceEligibilityService {
    private static final Set<String> FUNDED_STATUSES = Set.of("funded", "repaying", "settled");

    private final DistOrderMapper orderMapper;
    private final CarFinanceCaseMapper financeCaseMapper;

    public PurchaseInvoiceEligibilityVO evaluate(Long orderId) {
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            return new PurchaseInvoiceEligibilityVO(false, "购车订单不存在", null);
        }
        CarFinanceCase financeCase = null;
        if (PaymentType.LOAN.equals(order.getPaymentType())) {
            financeCase = financeCaseMapper.selectOne(new LambdaQueryWrapper<CarFinanceCase>()
                .eq(CarFinanceCase::getOrderId, orderId)
                .orderByDesc(CarFinanceCase::getId)
                .last("LIMIT 1"));
        }
        return evaluate(order, financeCase);
    }

    /** 纯规则入口，便于状态机测试覆盖所有时间顺序。 */
    public PurchaseInvoiceEligibilityVO evaluate(CarOrder order, CarFinanceCase financeCase) {
        if (order == null) {
            return new PurchaseInvoiceEligibilityVO(false, "购车订单不存在", null);
        }
        if (!"new_car".equals(order.getOrderType())) {
            return new PurchaseInvoiceEligibilityVO(false, "仅新车购车订单可以归档购车发票", flowType(order));
        }
        if (CarOrderStatus.CANCELED.equals(order.getOrderStatus())) {
            return new PurchaseInvoiceEligibilityVO(false, "订单已取消，不能归档购车发票", flowType(order));
        }
        if (order.getContractSignedTime() == null) {
            return new PurchaseInvoiceEligibilityVO(false, "购车合同尚未完成签署归档", flowType(order));
        }
        if (PaymentType.FULL.equals(order.getPaymentType()) || PaymentType.FREE_CAR.equals(order.getPaymentType())) {
            if (order.getFinalPaymentPaidTime() == null) {
                return new PurchaseInvoiceEligibilityVO(false,
                    PaymentType.FREE_CAR.equals(order.getPaymentType()) ? "免费车尾款尚未结算" : "全款尚未付清",
                    flowType(order));
            }
            return new PurchaseInvoiceEligibilityVO(true, "已完成合同签署和尾款结算，可以开票", flowType(order));
        }
        if (!PaymentType.LOAN.equals(order.getPaymentType())) {
            return new PurchaseInvoiceEligibilityVO(false, "订单付款方式不支持开具购车发票", flowType(order));
        }
        if (financeCase == null) {
            return new PurchaseInvoiceEligibilityVO(false, "贷款档案不存在或尚未审批", "LOAN");
        }
        if (financeCase.getApprovedTime() == null) {
            return new PurchaseInvoiceEligibilityVO(false, "贷款尚未审批通过", "LOAN");
        }
        if (order.getFinalPaymentPaidTime() == null) {
            return new PurchaseInvoiceEligibilityVO(false, "首付尚未支付", "LOAN");
        }
        if (!FUNDED_STATUSES.contains(financeCase.getStatus()) || financeCase.getFundedTime() == null) {
            return new PurchaseInvoiceEligibilityVO(false, "银行尚未完成放款", "LOAN");
        }
        if (order.getFinalPaymentPaidTime().isAfter(financeCase.getFundedTime())) {
            return new PurchaseInvoiceEligibilityVO(false, "首付时间晚于放款时间，请先核对金融流水", "LOAN");
        }
        return new PurchaseInvoiceEligibilityVO(true, "贷款已审批，首付及银行放款均已完成，可以开票", "LOAN");
    }

    public void assertEligible(Long orderId) {
        PurchaseInvoiceEligibilityVO eligibility = evaluate(orderId);
        if (!eligibility.isEligible()) {
            throw new ServiceException(eligibility.getReason());
        }
    }

    private String flowType(CarOrder order) {
        if (PaymentType.FULL.equals(order.getPaymentType())) return "FULL";
        if (PaymentType.FREE_CAR.equals(order.getPaymentType())) return "FREE_CAR";
        if (PaymentType.LOAN.equals(order.getPaymentType())) return "LOAN";
        return null;
    }
}
