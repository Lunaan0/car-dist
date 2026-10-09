package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;

/** 已提交出款尝试的收款来源；不按出款金额扣减收款，只用于退款资金互锁。 */
@Data
@TableName("payout_payment_source")
public class PayoutPaymentSource {
    @TableId(type = IdType.AUTO) private Long id;
    private Long payoutId;
    private Long paymentTransactionId;
    /** RESERVED 阻止退款；SPENT 表示已出款；RELEASED 仅由失败/关闭核销事务写入。 */
    private String claimStatus;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
