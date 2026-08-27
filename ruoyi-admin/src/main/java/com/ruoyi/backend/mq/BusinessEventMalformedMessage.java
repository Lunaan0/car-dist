package com.ruoyi.backend.mq;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 无法构造成稳定事件 Envelope 的原始消息诊断摘要。 */
@Data
@TableName("business_event_malformed_message")
public class BusinessEventMalformedMessage {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String diagnosticId;
    private String consumerName;
    private String messageId;
    private String routingKey;
    private String queueName;
    private String bodySha256;
    private String bodyPreview;
    private String errorMessage;
    private LocalDateTime firstFailedTime;
    private LocalDateTime lastFailedTime;
    private Integer retryCount;
    private LocalDateTime deadLetterTime;
}
