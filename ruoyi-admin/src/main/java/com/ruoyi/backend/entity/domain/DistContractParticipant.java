package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 电子合同流程中必须参与签署的个人或机构。 */
@Data
@TableName("dist_contract_participant")
public class DistContractParticipant {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long contractRecordId;
    private String participantType;
    private String participantRole;
    private Long participantUserId;
    private Long organizationId;
    private String participantName;
    private String participantMobile;
    private String participantIdCardNo;
    private String providerParticipantId;
    private Integer signOrder;
    private String signStatus;
    private LocalDateTime signedAt;
    private String failureReason;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
