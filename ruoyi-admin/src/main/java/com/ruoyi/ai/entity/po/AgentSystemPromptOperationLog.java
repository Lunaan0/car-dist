package com.ruoyi.ai.entity.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 提示词版本操作审计；只保存版本摘要和指针变化，不复制完整提示词正文。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("agent_system_prompt_operation_log")
public class AgentSystemPromptOperationLog extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String promptKey;
    private Long versionId;
    private String operationType;
    private String operationResult;
    private Long beforeVersionId;
    private Long afterVersionId;
    private String beforeSummary;
    private String afterSummary;
    private String errorMessage;
    private Long operatorId;
    private String operatorName;
}
