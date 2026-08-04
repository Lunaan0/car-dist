package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 归一化后的回调字段；原始请求体与签名头予以保留以便校验。 */
@Data
public class ElectronicContractCallbackDTO {
    private String flowId;
    private String eventType;
    private String flowStatus;
    private String participantId;
    private String participantRole;
    private String participantStatus;
    private String signedFileUrl;
    private String evidenceUrl;
    private Long occurredAt;
}
