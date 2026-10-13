package com.ruoyi.ai.entity.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** AI 客服系统提示词的唯一配置及当前生效版本指针。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("agent_system_prompt_config")
public class AgentSystemPromptConfig extends BaseEntity {
    @TableId(type = IdType.INPUT)
    private String promptKey;
    private String promptName;
    private Long activeVersionId;
}
