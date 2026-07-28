package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.CarPaymentRefundDTO;
import com.ruoyi.backend.entity.vo.CarPaymentVO;

/** 购车支付服务。 */
public interface ICarPaymentService {

    CarPaymentVO createOrGetPendingPayment(Long orderId);

    CarPaymentVO getLatestPayment(Long orderId);

    void confirmMockPayment(Long orderId);

    void refund(Long orderId, CarPaymentRefundDTO dto);
}
