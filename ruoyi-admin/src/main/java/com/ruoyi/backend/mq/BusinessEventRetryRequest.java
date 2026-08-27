package com.ruoyi.backend.mq;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 消费者死信的持久化人工重试请求，不直接在 HTTP 线程发布 RabbitMQ 消息。 */
@Data
@TableName("business_event_retry_request")
public class BusinessEventRetryRequest {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String eventId;
    private String consumerName;
    private String aggregateType;
    private Long aggregateId;
    private Long aggregateSequence;
    private String retryStatus;
    private Integer retryCount;
    private LocalDateTime nextRetryTime;
    private String lastError;
    private String claimToken;
    private LocalDateTime claimUntil;
    private String requestedBy;
    private LocalDateTime requestedTime;
    private LocalDateTime publishedTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
