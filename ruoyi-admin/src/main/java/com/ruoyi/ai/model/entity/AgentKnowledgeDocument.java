package com.ruoyi.ai.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** AI 客服知识库文档主表。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("agent_knowledge_document")
public class AgentKnowledgeDocument extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String documentKey;
    private String documentName;
    private String description;
    private String status;
    private Long publishedVersionId;
    private Integer rolloutPercent;
    private Long candidateVersionId;
}
