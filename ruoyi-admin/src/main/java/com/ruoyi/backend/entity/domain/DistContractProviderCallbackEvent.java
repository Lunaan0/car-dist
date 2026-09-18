package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 电子签供应商回调的最小审计事件；不保存回调原文、密钥或业务敏感字段。 */
@Data
@TableName("dist_contract_provider_callback_event")
public class DistContractProviderCallbackEvent {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String providerCode;
    private String messageId;
    private String flowId;
    private Long contractRecordId;
    private String callbackDigest;
    private String providerStatus;
    private String processStatus;
    private LocalDateTime receivedAt;
    private LocalDateTime processedAt;
    private String failureReason;
}
