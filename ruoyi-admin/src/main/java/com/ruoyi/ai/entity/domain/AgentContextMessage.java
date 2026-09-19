package com.ruoyi.ai.entity.domain;
import java.io.Serializable;
/** Redis中保存的短期上下文，仅保留角色与正文，不替代MySQL历史记录。 */
public record AgentContextMessage(String role, String content) implements Serializable {}
