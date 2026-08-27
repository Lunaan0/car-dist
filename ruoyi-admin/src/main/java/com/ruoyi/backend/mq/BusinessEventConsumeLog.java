package com.ruoyi.backend.mq;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;
import lombok.Data;

import java.time.LocalDateTime;

/** 记录每个消费者对同一事件的处理结果，避免至少一次投递造成重复副作用。 */
@Data
@TableName("business_event_consume_log")
public class BusinessEventConsumeLog {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String eventId;
    private String consumerName;
    private String consumeStatus;
    private String resultBusinessKey;
    private String errorMessage;
    private LocalDateTime consumedTime;
    private Integer retryCount;
    private LocalDateTime nextRetryTime;
    private String lastError;
    private LocalDateTime updatedTime;
    private LocalDateTime claimUntil;
    private String claimToken;
    private String messageId;
    private LocalDateTime deadLetterTime;
    private LocalDateTime createTime;

    /** 以下字段由管理查询按 Outbox、拓扑与重试请求动态补全，不属于消费幂等台账表。 */
    @TableField(exist = false)
    private String aggregateType;
    @TableField(exist = false)
    private Long aggregateId;
    @TableField(exist = false)
    private Long aggregateSequence;
    @TableField(exist = false)
    private String eventType;
    @TableField(exist = false)
    private String routingKey;
    @TableField(exist = false)
    private String queueName;
    @TableField(exist = false)
    private String retryRequestStatus;
    @TableField(exist = false)
    private String retryRequestedBy;
    @TableField(exist = false)
    private LocalDateTime retryRequestedTime;
    @TableField(exist = false)
    private LocalDateTime retryPublishedTime;
    @TableField(exist = false)
    private String retryRequestLastError;
}
