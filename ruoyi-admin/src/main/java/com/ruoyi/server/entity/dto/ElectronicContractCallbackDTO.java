package com.ruoyi.server.entity.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 归一化后的回调字段；正文只在请求线程中计算摘要，不保存完整回调原文。 */
@Data
public class ElectronicContractCallbackDTO {
    private String messageId;
    private String documentId;
    private String flowId;
    /** 企宗回调中的企业主体 OpenId，用于关联校验；不作为业务主数据写回。 */
    private String organizationOpenId;
    private String eventType;
    private String flowStatus;
    /** customerData 原文只在 HTTP 请求线程内参与关联校验；异步 Outbox 只传此 SHA-256 摘要。 */
    private String customerDataSha256;
    private String customerData;
    private String flowMessage;
    private Integer flowCallbackStatus;
    private String flowCallbackShowStatus;
    private String participantId;
    private String participantRole;
    private String participantStatus;
    private String signedFileUrl;
    private String evidenceUrl;
    private Long occurredAt;
    /** 供应商回调可能同时携带多个参与方，旧的单参与方字段仅保留兼容。 */
    private List<ElectronicContractParticipantCallbackDTO> participants = new ArrayList<>();
    /** 回调正文不落库；这里只保留去除企宗投递重试计数后的摘要用于幂等和问题定位。 */
    private String rawBodySha256;
    /** 兼容供应商无签名的统一接口；企宗回调不读取或伪造该字段。 */
    private String contentSignature;
}
