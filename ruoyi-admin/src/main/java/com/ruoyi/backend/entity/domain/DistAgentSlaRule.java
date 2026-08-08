package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 代理区域业务滞留判断规则，阈值统一按分钟保存。 */
@Data
@EqualsAndHashCode(callSuper = false)
@TableName("dist_agent_sla_rule")
public class DistAgentSlaRule extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String businessType;
    private String stageCode;
    private String ruleName;
    private Integer thresholdMinutes;
    private String severity;
    private String enabled;
}
