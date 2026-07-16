package com.ruoyi.agent.service;

import com.ruoyi.agent.model.KnowledgeFragment;
import com.ruoyi.agent.model.KnowledgeIndexStatus;

import java.util.List;

/**
 * 客服知识文档的入库、检索和状态查询边界。
 */
public interface IAgentKnowledgeService {

    /**
     * 强制重新读取 classpath Markdown 文档，并重建对应的向量记录。
     */
    KnowledgeIndexStatus reindex();

    /**
     * 启动阶段按需检查当前文档版本；仅当未入库或文档发生变化时才执行向量化。
     */
    KnowledgeIndexStatus ensureIndexed();

    /**
     * 按当前检索参数查找与用户问题最相关的知识片段。
     */
    List<KnowledgeFragment> search(String question);

    /**
     * 返回最近一次已完成的知识索引状态。
     */
    KnowledgeIndexStatus getStatus();
}
