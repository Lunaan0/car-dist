package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 与业务事实同事务写入的事件 Outbox。 */
@Data
@TableName("business_outbox")
public class BusinessOutbox {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String eventId;
    private String aggregateType;
    private Long aggregateId;
    private Long aggregateSequence;
    private String eventType;
    private String idempotencyKey;
    private String payloadJson;
    private String publishStatus;
    private Integer retryCount;
    private LocalDateTime nextRetryTime;
    private LocalDateTime publishedTime;
    private String lastError;
    private LocalDateTime createTime;
}
