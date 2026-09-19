package com.ruoyi.ai.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 知识库版本发布快照。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("agent_knowledge_release")
public class AgentKnowledgeRelease extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long documentId;
    private Long versionId;
    private Long previousVersionId;
    private String status;
    private Integer rolloutPercent;
    private LocalDateTime startsAt;
    private LocalDateTime endsAt;
    private Long releasedBy;
    private LocalDateTime releasedAt;
    private Long rollbackVersionId;
    private String releaseOpinion;
}
