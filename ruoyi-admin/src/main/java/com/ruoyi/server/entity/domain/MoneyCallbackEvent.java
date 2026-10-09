package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/** 已验签且匹配本地资金单据的通知队列；通知终态不直接覆盖渠道查单结果。 */
@Getter
@Setter
@TableName("money_callback_event")
public class MoneyCallbackEvent {
    @TableId(type = IdType.AUTO) private Long id;
    private String eventKey;
    private String payloadDigest;
    private String provider;
    private String notificationKind;
    private String channelProfileId;
    private Long targetId;
    private String targetNo;
    private String eventType;
    private String processStatus;
    private Long deliveryCount;
    private Integer attemptCount;
    private String leaseToken;
    private LocalDateTime leaseUntil;
    private LocalDateTime nextAttemptAt;
    private String resultCode;
    private LocalDateTime receivedAt;
    private LocalDateTime lastReceivedAt;
    private LocalDateTime processedAt;
}
