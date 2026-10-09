package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.entity.domain.BusinessOutbox;
import com.ruoyi.server.entity.domain.PaymentRefund;
import com.ruoyi.server.entity.domain.PaymentTransaction;
import com.ruoyi.server.mapper.PaymentRefundMapper;
import com.ruoyi.server.mapper.PaymentTransactionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.Objects;

/** 财务消费者使用已提交的退款事实，不能把取消或事件正文当作资金退回。 */
@Service
@RequiredArgsConstructor
public class MoneyRefundFactService {
    private final PaymentTransactionMapper transactions;
    private final PaymentRefundMapper refunds;
    private final ObjectMapper json;

    public record Completed(PaymentTransaction payment, boolean latePayment) { }

    public Completed requireCompleted(BusinessOutbox event) {
        try {
            JsonNode body=json.readTree(event.getPayloadJson());
            long id=body.path("transactionId").asLong(0);
            long amount=body.path("amountCents").asLong(0);
            String refundNo=body.path("refundNo").asText("");
            if (!"PAYMENT_REFUNDED".equals(event.getEventType()) || !"payment".equals(event.getAggregateType())
                || id<=0 || amount<=0 || refundNo.isBlank()) throw new ServiceException("退款事件缺少资金事实标识");
            PaymentTransaction payment=transactions.selectById(id);
            if (payment==null || !"REFUNDED".equals(payment.getStatus()) || payment.getRefundedTime()==null
                || !Objects.equals(payment.getBizId(),event.getAggregateId())
                || !Objects.equals(payment.getBizId(),body.path("bizId").asLong(0))
                || !Objects.equals(payment.getBizType(),body.path("bizType").asText())
                || !Objects.equals(payment.getTradeNo(),body.path("tradeNo").asText())
                || !Objects.equals(payment.getAmountCents(),amount)) throw new ServiceException("退款事件与原支付完成事实不一致");
            PaymentRefund refund=refunds.selectOne(new LambdaQueryWrapper<PaymentRefund>()
                .eq(PaymentRefund::getTransactionId,id).eq(PaymentRefund::getRefundNo,refundNo));
            if (refund==null || !"SUCCESS".equals(refund.getStatus()) || !Objects.equals(refund.getAmountCents(),amount))
                throw new ServiceException("原退款尚未确认成功或金额不一致");
            return new Completed(payment, Boolean.TRUE.equals(refund.getLatePayment()));
        } catch (com.fasterxml.jackson.core.JsonProcessingException exception) {
            throw new ServiceException("退款事件正文无法解析");
        }
    }
}
