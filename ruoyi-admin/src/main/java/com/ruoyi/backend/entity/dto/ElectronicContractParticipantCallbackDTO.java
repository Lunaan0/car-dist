package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 腾讯 ESS FlowStatusChange 回调中的单个签署参与方状态。 */
@Data
public class ElectronicContractParticipantCallbackDTO {
    private String participantId;
    private String participantRole;
    private Integer callbackStatus;
    private String callbackShowStatus;
    private Long occurredAt;
    private Integer approverType;
}
