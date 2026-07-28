package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.PaymentCreateDTO;
import com.ruoyi.backend.entity.dto.PaymentRefundDTO;
import com.ruoyi.backend.entity.vo.PaymentTransactionVO;

/** 面向所有应收业务的统一支付服务。 */
public interface IUniversalPaymentService {
    PaymentTransactionVO create(Long payerUserId, PaymentCreateDTO dto);
    PaymentTransactionVO getLatest(Long payerUserId, String bizType, Long bizId);
    void confirmMock(Long payerUserId, String tradeNo);
    void refund(Long payerUserId, String tradeNo, PaymentRefundDTO dto);
}
