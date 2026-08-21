package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 后台合同参与方审计视图，身份证号永不返回原文。 */
@Data
public class ContractParticipantManageVO {
    private Long id;
    private String participantType;
    private String participantRole;
    private Long participantUserId;
    private Long organizationId;
    private String participantName;
    private String participantMobileMasked;
    private String participantIdCardMasked;
    private Integer signOrder;
    private String signStatus;
    private LocalDateTime signedAt;
    private String failureReason;
}
