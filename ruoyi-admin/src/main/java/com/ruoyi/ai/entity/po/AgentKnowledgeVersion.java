package com.ruoyi.ai.entity.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** AI 客服知识库不可变版本。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("agent_knowledge_version")
public class AgentKnowledgeVersion extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long documentId;
    /** 创建该草稿时引用的原版本；已发布版本永不原地修改，便于审计与回滚。 */
    private Long sourceVersionId;
    private Integer versionNo;
    private String content;
    private String contentHash;
    private Integer contentLength;
    private String status;
    private Integer chunkCount;
    private String indexName;
    private String indexPrefix;
    private String indexStatus;
    private String errorMessage;
    /** Redis 向量被生命周期清理后记录时间；版本正文和发布历史仍保留在数据库中。 */
    private LocalDateTime vectorCleanedAt;
    private Long submittedBy;
    private Long reviewedBy;
    private String reviewOpinion;
    private LocalDateTime submittedAt;
    private LocalDateTime reviewedAt;
    private LocalDateTime indexedAt;
    private LocalDateTime publishedAt;
}
