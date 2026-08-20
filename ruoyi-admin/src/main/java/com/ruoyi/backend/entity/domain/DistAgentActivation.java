package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 代理账号开通状态；与账号启停、在岗状态分离，避免签约状态污染组织档案。 */
@Data
@EqualsAndHashCode(callSuper = false)
@TableName("dist_agent_activation")
public class DistAgentActivation extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long companyId;
    private String agentLevel;
    private String activationStatus;
    private Long contractRecordId;
    private LocalDateTime activatedAt;
    private LocalDateTime suspendedAt;
    private String failureReason;
    /** 代理资格来源：人工登记或门店推荐兑换。 */
    private String qualificationSourceType;
    private Long qualificationSourceId;
    @Version
    private Integer version;
}
