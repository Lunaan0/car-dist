package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 购车尾款支付前的费用就绪校验。
 *
 * <p>该规则独立于费用写入服务，使支付编排只依赖一项稳定的只读业务规则，
 * 同时允许费用服务在改价前关闭旧支付单而不形成循环依赖。</p>
 */
@Service
@RequiredArgsConstructor
public class FinalPaymentReadinessService {

    private final CarOrderInfoMapper orderInfoMapper;

    public void assertReadyForFinalPayment(Long orderId) {
        CarOrderInfo info = orderInfoMapper.selectById(orderId);
        if (info == null) {
            throw new ServiceException("购车订单缺少价格快照");
        }
        assertReadyForFinalPayment(info);
    }

    public void assertReadyForFinalPayment(CarOrderInfo info) {
        if (info.getCustomerServiceFeeCents() == null || info.getGpsFeeCents() == null
            || info.getConfirmedPurchaseTaxCents() == null || info.getConfirmedInsuranceCents() == null
            || info.getConfirmedLicenseFeeCents() == null) {
            throw new ServiceException("五项最终费用尚未全部登记");
        }
        if (!PurchaseFeeFinalizationService.STATUS_CONFIRMED.equals(info.getFeeAdjustmentStatus())) {
            throw new ServiceException("请先由后台和购车人依次确认五项最终费用");
        }
    }
}
