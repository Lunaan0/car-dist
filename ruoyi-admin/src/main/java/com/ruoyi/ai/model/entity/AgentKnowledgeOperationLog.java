package com.ruoyi.ai.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 知识库管理操作审计记录；只保存摘要，不保存 Markdown 正文。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("agent_knowledge_operation_log")
public class AgentKnowledgeOperationLog extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long documentId;
    private Long versionId;
    private Long releaseId;
    private String operationType;
    private String operationResult;
    private String beforeSummary;
    private String afterSummary;
    private String errorMessage;
    private Long operatorId;
    private String operatorName;
}
