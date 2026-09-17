package com.ruoyi.agent.service.impl;

import com.ruoyi.agent.model.KnowledgeChunk;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 按二级 Markdown 标题切分客服知识库。
 *
 * <p>客服知识文档以二级标题区分业务主题。先按标题切分可以避免把“金融审批”与“道路救援”等无关内容
 * 放入同一个向量；只有超过长度上限的主题才按字符继续拆分，并使用重叠文本保留上下文。</p>
 */
public final class AgentKnowledgeDocumentSplitter {

    private static final Pattern SECOND_LEVEL_HEADING = Pattern.compile("(?m)^##\\s+(.+?)\\s*$");

    private AgentKnowledgeDocumentSplitter() {
    }

    public static List<KnowledgeChunk> split(String markdown, String resourceName, String documentVersion,
                                              int chunkSize, int chunkOverlap) {
        if (markdown == null || markdown.isBlank()) {
            return List.of();
        }
        if (chunkSize <= 0 || chunkOverlap < 0 || chunkOverlap >= chunkSize) {
            throw new IllegalArgumentException("知识库切片参数不合法");
        }

        List<KnowledgeChunk> chunks = new ArrayList<>();
        Matcher matcher = SECOND_LEVEL_HEADING.matcher(markdown);
        List<HeadingRange> sections = new ArrayList<>();
        while (matcher.find()) {
            sections.add(new HeadingRange(matcher.start(), matcher.end(), matcher.group(1).trim()));
        }

        if (sections.isEmpty()) {
            appendChunks(chunks, resourceName, documentVersion, "未分类", markdown.trim(), chunkSize, chunkOverlap);
            return chunks;
        }

        for (int index = 0; index < sections.size(); index++) {
            HeadingRange current = sections.get(index);
            int sectionEnd = index + 1 < sections.size() ? sections.get(index + 1).start() : markdown.length();
            appendChunks(chunks, resourceName, documentVersion, current.title(), markdown.substring(current.start(), sectionEnd).trim(),
                chunkSize, chunkOverlap);
        }
        return chunks;
    }

    private static void appendChunks(List<KnowledgeChunk> chunks, String resourceName, String documentVersion,
                                     String title, String section, int chunkSize, int chunkOverlap) {
        for (int start = 0; start < section.length(); ) {
            int end = Math.min(section.length(), start + chunkSize);
            String content = section.substring(start, end).trim();
            if (!content.isEmpty()) {
                // 版本摘要必须参与 ID，保证灰度和回滚版本在 Redis 中拥有互不覆盖的向量记录。
                String idSeed = resourceName + ':' + documentVersion + ':' + title + ':' + chunks.size();
                String id = UUID.nameUUIDFromBytes(idSeed.getBytes(StandardCharsets.UTF_8)).toString();
                chunks.add(new KnowledgeChunk(id, title, content));
            }
            if (end == section.length()) {
                return;
            }
            start = end - chunkOverlap;
        }
    }

    private record HeadingRange(int start, int end, String title) {
    }
}
