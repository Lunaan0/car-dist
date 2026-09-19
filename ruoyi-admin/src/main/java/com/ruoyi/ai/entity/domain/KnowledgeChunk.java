package com.ruoyi.ai.entity.domain;

/**
 * 知识文档切片的领域对象。
 *
 * <p>标题与正文分离保存，标题既用于向量检索时补足语义，也用于将来向客户端展示回答引用来源。</p>
 */
public record KnowledgeChunk(String id, String title, String content) {
}
