package com.ruoyi.ai.service;

import com.ruoyi.ai.model.domain.KnowledgeFragment;
import com.ruoyi.ai.model.domain.KnowledgeCurrentContent;
import com.ruoyi.ai.model.domain.KnowledgeIndexStatus;
import com.ruoyi.ai.model.entity.AgentKnowledgeDocument;
import com.ruoyi.ai.model.entity.AgentKnowledgeVersion;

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

    /** 按当前用户的稳定灰度分流选择知识版本。 */
    default List<KnowledgeFragment> search(String question, Long userId) {
        return search(question);
    }

    /** 后台检索测试按指定版本摘要过滤，不受当前灰度指针影响。 */
    default List<KnowledgeFragment> searchVersion(String question, String documentVersion) {
        return search(question, null).stream()
            .filter(fragment -> documentVersion == null || documentVersion.equals(fragment.documentVersion()))
            .toList();
    }

    /** 为后台审核版本预构建向量，不影响当前线上版本。 */
    void indexVersion(AgentKnowledgeVersion version);

    /** 原子切换运行时版本指针和灰度比例。 */
    void activateVersion(AgentKnowledgeDocument document, AgentKnowledgeVersion version, int rolloutPercent);

    /** 停止没有稳定版本的灰度发布，避免首个候选版本继续被路由。 */
    void deactivateVersion(AgentKnowledgeDocument document);

    /**
     * 返回最近一次已完成的知识索引状态。
     */
    KnowledgeIndexStatus getStatus();

    /**
     * 读取当前稳定生效版本的原始 Markdown，供后台联调确认线上实际检索的知识内容。
     */
    KnowledgeCurrentContent getCurrentContent();
}
