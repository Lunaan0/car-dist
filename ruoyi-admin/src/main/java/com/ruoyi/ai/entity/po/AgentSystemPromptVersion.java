package com.ruoyi.ai.entity.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** AI 客服系统提示词版本；草稿可编辑，提交审核后的已发布正文不可原地修改。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("agent_system_prompt_version")
public class AgentSystemPromptVersion extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String promptKey;
    private Integer versionNo;
    private Long sourceVersionId;
    private String content;
    private String contentHash;
    private Integer contentLength;
    private String status;
    private Long submittedBy;
    private LocalDateTime submittedAt;
    private Long reviewedBy;
    private String reviewOpinion;
    private LocalDateTime reviewedAt;
    private LocalDateTime publishedAt;
}
