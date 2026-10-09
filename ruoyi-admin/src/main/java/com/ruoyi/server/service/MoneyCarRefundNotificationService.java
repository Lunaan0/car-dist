package com.ruoyi.server.service;

import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.entity.domain.*;
import org.springframework.stereotype.Service;
import java.util.*;

/** 未交付取消退款通知进入个人 Outbox，按原取消单与进度去重。 */
@Service
public class MoneyCarRefundNotificationService {
    public static void appendCancellationProgress(IBusinessOutboxService outbox,CarOrderCancellation record,String state) {
        String title,content;
        switch(state) {
            case "CANCELLED" -> {title="订单已取消";content="订单已取消，原收款将按原支付方式处理，请查看最新退款进度。";}
            case "SUCCESS" -> {title="取消退款处理完成";content="平台已完成本次取消退款核销。请查看原订单和支付渠道的最新结果，测试款项不代表真实资金。";}
            case "PROCESSING" -> {title="取消退款处理中";content="原收款退款仍在处理中，请查看最新进度，无需重复取消或申请。";}
            case "NEEDS_REVIEW" -> {title="取消退款待核查";content="部分款项尚未完成退款，请联系平台核查原订单。";}
            default -> throw new ServiceException("取消退款通知状态无效");
        }
        append(outbox,"cancel:"+record.getId()+":"+state+":"+record.getTotalAmountCents(),record.getId(),record.getOrderId(),record.getApplicantUserId(),title,content);
    }

    private static void append(IBusinessOutboxService outbox,String key,Long id,Long orderId,Long owner,String title,String content) {
        if(id==null || id<=0 || orderId==null || orderId<=0 || owner==null || owner<=0) throw new ServiceException("退款通知缺少原申请或车主");
        // 入口只携带原订单ID，结果页重新读取本人订单；通知正文不作为退款成功凭据。
        outbox.append("car_refund_personal",orderId,DistMessageNotifyService.EVENT_PERSONAL_SCENE_PUBLISH,"car-refund-personal:"+key,
            Map.of("sceneCode","order","receiverUserId",owner,"outId","cr:"+key,"title",title,"content",content,
                "businessTargetType","CAR_REFUND","businessOrderId",orderId));
    }
}
