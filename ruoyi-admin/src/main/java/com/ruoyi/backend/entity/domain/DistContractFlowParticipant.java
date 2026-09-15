package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 流程中一个业务参与方到腾讯 RecipientId 的映射。 */
@Data
@TableName("dist_contract_flow_participant")
public class DistContractFlowParticipant {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long flowConfigId;
    private String participantRole;
    private String participantType;
    private Integer approverType;
    private String recipientId;
    private String recipientSource;
    private String customApproverTag;
    private Integer signOrder;
    private String notifyType;
    private Boolean required;
    private Boolean enabled;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
