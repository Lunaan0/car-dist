package com.ruoyi.server.entity.dto;

import lombok.Data;

/** 企宗电子签 FlowStatusChange 回调中的单个签署参与方状态。 */
@Data
public class ElectronicContractParticipantCallbackDTO {
    private String participantId;
    private String participantRole;
    private String participantName;
    private String participantMobile;
    private String participantOrganizationName;
    private String participantOrganizationOpenId;
    private String providerRoleName;
    private String callbackMessage;
    private Integer signOrder;
    private Integer callbackStatus;
    private String callbackShowStatus;
    private Long occurredAt;
    private Integer approverType;
}
