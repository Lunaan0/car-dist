package com.ruoyi.backend.entity.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 归一化后的回调字段；原始请求体与签名头予以保留以便校验。 */
@Data
public class ElectronicContractCallbackDTO {
    private String messageId;
    private String documentId;
    private String flowId;
    private String eventType;
    private String flowStatus;
    private Integer flowCallbackStatus;
    private String flowCallbackShowStatus;
    private String participantId;
    private String participantRole;
    private String participantStatus;
    private String signedFileUrl;
    private String evidenceUrl;
    private Long occurredAt;
    /** 腾讯回调可能同时携带多个参与方，旧的单参与方字段仅保留兼容。 */
    private List<ElectronicContractParticipantCallbackDTO> participants = new ArrayList<>();
    /** 已验签的原始腾讯报文，用于 Outbox 审计和人工重放；正式部署应限制其访问权限。 */
    private String rawBody;
    private String rawBodySha256;
    private String contentSignature;
}
