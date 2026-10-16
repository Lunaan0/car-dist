package com.ruoyi.ai.service.impl;

import com.ruoyi.ai.config.AgentProperties;
import com.ruoyi.ai.entity.po.AgentKnowledgeDocument;
import com.ruoyi.ai.entity.po.AgentKnowledgeVersion;
import com.ruoyi.ai.mapper.AgentKnowledgeDocumentMapper;
import com.ruoyi.ai.mapper.AgentKnowledgeVersionMapper;
import com.ruoyi.ai.entity.domain.KnowledgeChunk;
import com.ruoyi.ai.entity.domain.KnowledgeCurrentContent;
import com.ruoyi.ai.entity.domain.KnowledgeFragment;
import com.ruoyi.ai.entity.domain.KnowledgeIndexManifest;
import com.ruoyi.ai.entity.domain.KnowledgeIndexStatus;
import com.ruoyi.ai.service.IAgentKnowledgeService;
import com.ruoyi.ai.utils.AgentKnowledgeDocumentSplitter;
import com.ruoyi.ai.utils.AgentKnowledgeVectorStoreSupport;
import com.ruoyi.ai.utils.KnowledgeIndexManifestKeys;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.common.utils.SecurityUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Locale;
import java.util.Set;
import java.util.HashSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Redis Stack 向量知识库的入库与检索服务。
 *
 * <p>为了避免每次应用启动都重复调用嵌入接口，这里会把最近一次成功入库的文档版本和切片清单持久化到 Redis。
 * 清单按向量索引和嵌入模型隔离，因此切换嵌入模型后会重新生成向量；版本未变化且清单完整时直接跳过。
 * 新版本使用独立切片 ID 写入，避免灰度和回滚版本互相覆盖。</p>
 */
@Service
@Slf4j
public class AgentKnowledgeServiceImpl implements IAgentKnowledgeService {

    private static final String RESOURCE_NAME = "customer-service-business-knowledge.md";
    private static final String ACTIVE_KEY = "agent:knowledge:active";
    private static final double RAG_CANDIDATE_THRESHOLD = 0.40D;
    private static final Set<String> GENERIC_QUERY_BIGRAMS = Set.of(
        "如何", "怎么", "是否", "可以", "能否", "有没有", "需要", "请问", "帮我", "一下",
        "什么", "哪些", "当前", "规则", "查询", "告诉", "说明", "平台", "用户", "客户", "方式", "问题", "情况"
    );
    private static final Pattern FAQ_QUESTION_HEADING = Pattern.compile(
        "(?m)^#{3,6}\\s+.*?用户问[“「]([^”」]+)[”」]\\s*$");

    private final VectorStore vectorStore;
    private final AgentProperties properties;
    private final RedisCache redisCache;
    private final AgentKnowledgeDocumentMapper documentMapper;
    private final AgentKnowledgeVersionMapper versionMapper;
    private final AgentKnowledgeVectorStoreSupport vectorStoreSupport;
    private volatile KnowledgeIndexStatus status = KnowledgeIndexStatus.notIndexed();
    private volatile CachedKnowledgeContent cachedKnowledgeContent;

    @Autowired
    public AgentKnowledgeServiceImpl(VectorStore vectorStore, AgentProperties properties, RedisCache redisCache,
                                     AgentKnowledgeDocumentMapper documentMapper, AgentKnowledgeVersionMapper versionMapper,
                                     AgentKnowledgeVectorStoreSupport vectorStoreSupport) {
        this.vectorStore = vectorStore;
        this.properties = properties;
        this.redisCache = redisCache;
        this.documentMapper = documentMapper;
        this.versionMapper = versionMapper;
        this.vectorStoreSupport = vectorStoreSupport;
    }

    public AgentKnowledgeServiceImpl(VectorStore vectorStore, AgentProperties properties, RedisCache redisCache,
                                     AgentKnowledgeDocumentMapper documentMapper, AgentKnowledgeVersionMapper versionMapper) {
        this(vectorStore, properties, redisCache, documentMapper, versionMapper,
            new AgentKnowledgeVectorStoreSupport(vectorStore, properties));
    }

    /** 兼容仅使用 classpath 知识库的历史测试和集成调用。 */
    public AgentKnowledgeServiceImpl(VectorStore vectorStore, AgentProperties properties, RedisCache redisCache) {
        this(vectorStore, properties, redisCache, null, null);
    }

    @Override
    public synchronized KnowledgeIndexStatus reindex() {
        AgentKnowledgeVersion published = requirePublishedVersion();
        indexVersionWithFailureMark(published, true);
        AgentKnowledgeDocument document = documentMapper.selectById(published.getDocumentId());
        // 灰度已停用，重建索引只恢复数据库指定的稳定版本。
        activateVersion(document, published, 0);
        return status;
    }

    @Override
    public synchronized KnowledgeIndexStatus ensureIndexed() {
        try {
            if (documentMapper == null || versionMapper == null) throw new IllegalStateException("knowledge database unavailable");
            AgentKnowledgeDocument configured = documentMapper.selectOne(new LambdaQueryWrapper<AgentKnowledgeDocument>()
                .eq(AgentKnowledgeDocument::getDocumentKey, RESOURCE_NAME.replace(".md", ""))
                .last("LIMIT 1"));
            if (configured != null && configured.getPublishedVersionId() != null) {
                AgentKnowledgeVersion version = versionMapper.selectById(configured.getPublishedVersionId());
                if (version != null) {
                    if (!StringUtils.hasText(version.getContent())) throw new IllegalStateException("当前发布版本正文为空");
                    if (!isManifestValid(version)) indexVersion(version);
                    // 灰度已停用：历史 candidate/rollout 字段只用于审计，启动只恢复稳定版本。
                    activateVersion(configured, version, 0);
                    return status;
                }
            }
            if (configured != null && configured.getPublishedVersionId() == null) {
                // 迁移脚本只写入文档元数据，首次启动幂等导入 classpath 内容作为版本 1。
                String content = properties.getKnowledgeContent();
                AgentKnowledgeVersion initial = new AgentKnowledgeVersion();
                initial.setDocumentId(configured.getId());
                initial.setVersionNo(1);
                initial.setContent(content);
                initial.setContentHash(sha256(content));
                initial.setContentLength(content.length());
                initial.setStatus("published");
                initial.setIndexStatus("not_indexed");
                initial.setCreateBy("system");
                initial.setUpdateBy("system");
                versionMapper.insert(initial);
                configured.setPublishedVersionId(initial.getId());
                configured.setStatus("published");
                configured.setRolloutPercent(0);
                documentMapper.updateById(configured);
                indexVersion(initial);
                activateVersion(configured, initial, 0);
                return status;
            }
            throw new IllegalStateException("当前知识库不存在可用发布版本");
        } catch (RuntimeException exception) {
            // 数据库或 embedding 暂时不可用时保持原活动指针，不得切换到过期 classpath 内容。
            KnowledgeIndexStatus existing = readRuntimeStatus();
            if (existing != null && existing.active()) {
                status = existing;
                return existing;
            }
            throw exception;
        }
    }

    @Override
    public List<KnowledgeFragment> search(String question) {
        Long userId = null;
        try { userId = SecurityUtils.getUserId(); } catch (RuntimeException ignored) { }
        return search(question, userId);
    }

    @Override
    public List<KnowledgeFragment> search(String question, Long userId) {
        if (!StringUtils.hasText(question)) {
            return List.of();
        }
        String version = resolveVersion(userId);
        return searchByVersion(question, version, true);
    }

    @Override
    public List<KnowledgeFragment> searchVersion(String question, String documentVersion) {
        if (!StringUtils.hasText(question)) return List.of();
        return searchByVersion(question, documentVersion, false);
    }

    private List<KnowledgeFragment> searchByVersion(String question, String version, boolean activeRequest) {
        long startedAt = System.nanoTime();
        String queryHash = sha256(question).substring(0, 12);
        if (!StringUtils.hasText(version)) {
            log.warn("客服知识检索故障 requestContext={} queryHash={} reason=active_version_missing elapsedMs={}",
                retrievalRequestContext(), queryHash, elapsedMillis(startedAt));
            throw new ServiceException("客服知识索引暂不可用");
        }
        KnowledgeIndexStatus runtimeStatus = activeRequest ? readRuntimeStatus() : null;
        List<KnowledgeFragment> exactMatches = searchExactQuestionMatch(question, version);
        if (!exactMatches.isEmpty()) {
            log.info("客服知识检索决策 requestContext={} queryHash={} version={} versionId={} manifestValid={} indexedChunkCount={} method=faq_exact decision=hit candidates={} elapsedMs={}",
                retrievalRequestContext(), queryHash, version, runtimeStatus == null ? null : runtimeStatus.versionId(),
                runtimeStatus != null && runtimeStatus.manifestValid(),
                runtimeStatus == null ? null : runtimeStatus.documentCount(),
                summarizeCandidates(exactMatches), elapsedMillis(startedAt));
            return exactMatches;
        }
        if (activeRequest) {
            List<KnowledgeFragment> bundledFaqMatches = searchBundledFaqMatch(question);
            if (!bundledFaqMatches.isEmpty()) {
                KnowledgeFragment match = bundledFaqMatches.get(0);
                log.info("客服知识检索决策 requestContext={} queryHash={} version={} versionId={} manifestValid={} indexedChunkCount={} method=faq_bundled decision=hit bundledVersion={} candidates={} elapsedMs={}",
                    retrievalRequestContext(), queryHash, version, runtimeStatus == null ? null : runtimeStatus.versionId(),
                    runtimeStatus != null && runtimeStatus.manifestValid(),
                    runtimeStatus == null ? null : runtimeStatus.documentCount(), match.documentVersion(),
                    summarizeCandidates(bundledFaqMatches), elapsedMillis(startedAt));
                return bundledFaqMatches;
            }
        }
        // 精确 FAQ 可以直接使用已发布正文或内置 FAQ 命中；只有需要向量召回时才要求索引清单有效。
        if (activeRequest && (runtimeStatus == null || !runtimeStatus.active() || !runtimeStatus.manifestValid()
            || !Objects.equals(version, runtimeStatus.activeVersion()))) {
            log.warn("客服知识检索故障 requestContext={} queryHash={} reason=index_state_unavailable requestedVersion={} activeVersion={} versionId={} manifestValid={} elapsedMs={}",
                retrievalRequestContext(), queryHash, version, runtimeStatus == null ? null : runtimeStatus.activeVersion(),
                runtimeStatus == null ? null : runtimeStatus.versionId(),
                runtimeStatus != null && runtimeStatus.manifestValid(), elapsedMillis(startedAt));
            throw new ServiceException("客服知识索引暂不可用");
        }
        AgentProperties.Rag rag = properties.getRag();
        double candidateThreshold = Math.min(rag.getSimilarityThreshold(), RAG_CANDIDATE_THRESHOLD);
        FilterExpressionBuilder filters = new FilterExpressionBuilder();
        /*
         * Spring AI 1.0 的 Redis TAG 过滤转换器不会转义 TAG 值中的标点符号，
         * 而文档键通常来自文件名，可能包含连字符。先转义查询值，保留 Redis
         * 侧的文档键 + 版本双重过滤；返回结果后仍做原始值校验，避免脏数据混入。
        */
        var versionFilter = filters.and(
            filters.eq("document_key", escapeRedisTagValue(RESOURCE_NAME.replace(".md", ""))),
            filters.eq("document_version", escapeRedisTagValue(version))).build();
        List<Document> vectorDocuments;
        try {
            vectorDocuments = vectorStore.similaritySearch(SearchRequest.builder()
                .query(question)
                // 先多召回一些候选；后续再用原阈值或中文关键词重合判断，避免单一高阈值漏掉用户换种说法的问题。
                .topK(Math.max(rag.getTopK(), 8))
                .similarityThreshold(candidateThreshold)
                .filterExpression(versionFilter)
                .build());
        } catch (RuntimeException exception) {
            log.warn("客服向量检索异常 requestContext={} queryHash={} version={} versionId={} manifestValid={} failureType={} elapsedMs={}",
                retrievalRequestContext(), queryHash, version, runtimeStatus == null ? null : runtimeStatus.versionId(),
                runtimeStatus != null && runtimeStatus.manifestValid(), exception.getClass().getSimpleName(),
                elapsedMillis(startedAt));
            throw exception;
        }
        List<KnowledgeFragment> candidates = vectorDocuments.stream()
            .filter(document -> Objects.equals(RESOURCE_NAME.replace(".md", ""), String.valueOf(document.getMetadata().get("document_key"))))
            .filter(document -> Objects.equals(version, String.valueOf(document.getMetadata().get("document_version"))))
            .map(document -> new KnowledgeFragment(document.getId(),
                String.valueOf(document.getMetadata().getOrDefault("title", "未分类知识")),
                document.getText(),
                document.getScore() == null ? 0D : document.getScore(),
                String.valueOf(document.getMetadata().getOrDefault("document_version", "")),
                String.valueOf(document.getMetadata().getOrDefault("source", RESOURCE_NAME))))
            .toList();
        List<KnowledgeFragment> accepted = new ArrayList<>();
        List<String> candidateDecisions = new ArrayList<>();
        for (KnowledgeFragment fragment : candidates) {
            String matchReason = fragment.score() >= rag.getSimilarityThreshold() ? "score"
                : hasSufficientKeywordOverlap(question, fragment.title(), fragment.content()) ? "keyword_overlap" : null;
            candidateDecisions.add(fragment.id() + "@" + String.format(Locale.ROOT, "%.4f", fragment.score())
                + (matchReason == null ? ":rejected" : ":" + matchReason));
            if (matchReason != null) accepted.add(fragment);
        }
        accepted.sort(Comparator.comparingDouble(KnowledgeFragment::score).reversed()
            .thenComparing(KnowledgeFragment::id, Comparator.nullsLast(String::compareTo)));
        List<KnowledgeFragment> results = accepted.stream().limit(rag.getTopK()).toList();
        log.info("客服知识检索决策 requestContext={} queryHash={} version={} versionId={} manifestValid={} indexedChunkCount={} method=vector decision={} candidateThreshold={} acceptThreshold={} candidates={} results={} elapsedMs={}",
            retrievalRequestContext(), queryHash, version, runtimeStatus == null ? null : runtimeStatus.versionId(),
            runtimeStatus != null && runtimeStatus.manifestValid(),
            runtimeStatus == null ? null : runtimeStatus.documentCount(),
            results.isEmpty() ? "empty" : "hit", candidateThreshold, rag.getSimilarityThreshold(),
            String.join(",", candidateDecisions), summarizeCandidates(results), elapsedMillis(startedAt));
        return results;
    }

    /** 对 FAQ 标题里的长问题做一次确定性兜底，避免向量分数略低于阈值时错误转人工。 */
    private List<KnowledgeFragment> searchExactQuestionMatch(String question, String version) {
        String normalizedQuestion = normalizeFaqMatchText(question);
        if (versionMapper == null) return List.of();

        String content = loadKnowledgeContent(version);
        if (!StringUtils.hasText(content)) return List.of();
        AgentProperties.Rag rag = properties.getRag();
        List<KnowledgeChunk> chunks = AgentKnowledgeDocumentSplitter.split(content, RESOURCE_NAME, version,
            rag.getChunkSize(), rag.getChunkOverlap());
        for (KnowledgeChunk chunk : chunks) {
            Matcher faqMatcher = FAQ_QUESTION_HEADING.matcher(chunk.content());
            while (faqMatcher.find()) {
                if (matchesFaqQuestion(question, faqMatcher.group(1))) {
                    return List.of(new KnowledgeFragment(chunk.id(), chunk.title(), chunk.content(), 1D, version, RESOURCE_NAME));
                }
            }
            String normalizedChunk = normalizeKnowledgeText(chunk.title() + chunk.content());
            if (containsLongQuestionPhrase(normalizedQuestion, normalizedChunk)) {
                return List.of(new KnowledgeFragment(chunk.id(), chunk.title(), chunk.content(), 1D, version, RESOURCE_NAME));
            }
        }
        return List.of();
    }

    /** 已发布版缺少新加入的常见问题时，仅从随应用发布的 FAQ 标题中做精确兜底。 */
    private List<KnowledgeFragment> searchBundledFaqMatch(String question) {
        String content = properties.getKnowledgeContent();
        if (!StringUtils.hasText(content)) return List.of();
        String bundledVersion = sha256(content);
        AgentProperties.Rag rag = properties.getRag();
        List<KnowledgeChunk> chunks = AgentKnowledgeDocumentSplitter.split(content, RESOURCE_NAME, bundledVersion,
            rag.getChunkSize(), rag.getChunkOverlap());
        for (KnowledgeChunk chunk : chunks) {
            Matcher faqMatcher = FAQ_QUESTION_HEADING.matcher(chunk.content());
            while (faqMatcher.find()) {
                if (matchesFaqQuestion(question, faqMatcher.group(1))) {
                    return List.of(new KnowledgeFragment(chunk.id(), chunk.title(), chunk.content(), 1D,
                        bundledVersion, "classpath:" + RESOURCE_NAME));
                }
            }
        }
        return List.of();
    }

    /** FAQ 标题允许用户省略轻微措辞差异，例如“首付比例”和“首付”，仍能命中对应原文。 */
    private boolean matchesFaqQuestion(String question, String faqQuestion) {
        String normalizedQuestion = normalizeFaqMatchText(question);
        String normalizedFaqQuestion = normalizeFaqMatchText(faqQuestion);
        if (normalizedFaqQuestion.length() >= 6 && normalizedQuestion.contains(normalizedFaqQuestion)) return true;
        // 同一个首付调整意图可能有“按揭首付”“车贷首付”“首付比例能否变更”等不同说法。
        // 只在 FAQ 标题和本轮问题都明确包含首付与调整意图时兜底，避免宽泛关键词造成误命中。
        return isDownPaymentAdjustmentQuestion(normalizedQuestion)
            && isDownPaymentAdjustmentQuestion(normalizedFaqQuestion);
    }

    private boolean isDownPaymentAdjustmentQuestion(String normalizedText) {
        boolean mentionsDownPayment = normalizedText.contains("首付");
        boolean asksAdjustment = normalizedText.contains("调整") || normalizedText.contains("修改")
            || normalizedText.contains("变更") || normalizedText.contains("改变") || normalizedText.contains("变动");
        return mentionsDownPayment && asksAdjustment;
    }

    private String normalizeFaqMatchText(String text) {
        return normalizeKnowledgeText(text)
            .replace("按揭的首付", "首付")
            .replace("按揭首付", "首付")
            .replace("贷款的首付", "首付")
            .replace("贷款首付", "首付")
            .replace("车贷首付", "首付")
            .replace("首付款", "首付")
            .replace("首付比例", "首付");
    }

    /** 将同步 RAG 查询日志关联到 Controller 已保存的本轮消息 ID，不依赖原始问题文本。 */
    private String retrievalRequestContext() {
        return "traceId=" + mdcValue("agentTraceId")
            + " conversationId=" + mdcValue("agentConversationId")
            + " userMessageId=" + mdcValue("agentUserMessageId")
            + " assistantMessageId=" + mdcValue("agentAssistantMessageId");
    }

    private String mdcValue(String key) {
        String value = MDC.get(key);
        return value == null ? "-" : value;
    }

    private long elapsedMillis(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000L;
    }

    private String summarizeCandidates(List<KnowledgeFragment> fragments) {
        return fragments.stream()
            .map(fragment -> fragment.id() + "@" + String.format(Locale.ROOT, "%.4f", fragment.score()))
            .collect(java.util.stream.Collectors.joining(","));
    }

    private boolean containsLongQuestionPhrase(String question, String chunk) {
        int longestMatch = Math.min(24, question.length());
        for (int phraseLength = longestMatch; phraseLength >= 12; phraseLength--) {
            for (int start = 0; start + phraseLength <= question.length(); start++) {
                if (chunk.contains(question.substring(start, start + phraseLength))) return true;
            }
        }
        return false;
    }

    private String normalizeKnowledgeText(String text) {
        return Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFKC)
            .toLowerCase(Locale.ROOT)
            .replaceAll("[\\s\\p{Punct}，。！？、；：‘’“”【】（）《》]+", "");
    }

    /**
     * 低于配置阈值的向量候选只有在与问题共享足够多的中文相邻词组时才保留，
     * 避免为降低误转人工而把明显无关的知识片段交给模型。
     */
    private boolean hasSufficientKeywordOverlap(String question, String title, String content) {
        Set<String> queryBigrams = meaningfulBigrams(normalizeKnowledgeText(question));
        if (queryBigrams.isEmpty()) return false;
        Set<String> contentBigrams = meaningfulBigrams(normalizeKnowledgeText(title + " " + content));
        int matched = 0;
        for (String bigram : queryBigrams) {
            if (contentBigrams.contains(bigram)) matched++;
        }
        int requiredMatches = queryBigrams.size() <= 3 ? 1 : 2;
        double coverage = matched / (double) queryBigrams.size();
        return matched >= requiredMatches && coverage >= 0.30D;
    }

    private Set<String> meaningfulBigrams(String normalizedText) {
        Set<String> bigrams = new HashSet<>();
        for (int index = 0; index + 1 < normalizedText.length(); index++) {
            String bigram = normalizedText.substring(index, index + 2);
            if (!GENERIC_QUERY_BIGRAMS.contains(bigram)) bigrams.add(bigram);
        }
        return bigrams;
    }

    private String loadKnowledgeContent(String version) {
        CachedKnowledgeContent cached = cachedKnowledgeContent;
        if (cached != null && Objects.equals(cached.version(), version)) return cached.content();
        synchronized (this) {
            cached = cachedKnowledgeContent;
            if (cached != null && Objects.equals(cached.version(), version)) return cached.content();
            try {
                AgentKnowledgeVersion activeVersion = versionMapper.selectOne(new LambdaQueryWrapper<AgentKnowledgeVersion>()
                    .eq(AgentKnowledgeVersion::getContentHash, version)
                    .last("LIMIT 1"));
                String content = activeVersion == null ? null : activeVersion.getContent();
                if (!StringUtils.hasText(content)) {
                    // 发布指针指向的正文暂时不可读时不能缓存空值，否则精确 FAQ 会持续失效。
                    throw new ServiceException("客服知识版本正文暂不可用");
                }
                cachedKnowledgeContent = new CachedKnowledgeContent(version, content);
                return content;
            } catch (RuntimeException exception) {
                log.warn("客服知识精确 FAQ 读取故障 requestContext={} version={} failureType={}",
                    retrievalRequestContext(), version, exception.getClass().getSimpleName());
                throw exception;
            }
        }
    }

    /**
     * 转义 RediSearch TAG 查询中的保留标点。metadata 中保存的仍是原始文档键，
     * 这里只处理查询表达式，避免把业务标识改成另一套值。
     */
    private String escapeRedisTagValue(String value) {
        if (value == null) return null;
        String reserved = ",.<>{}[]\"':;!@#$%^&*()-+=~|\\";
        StringBuilder escaped = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (reserved.indexOf(character) >= 0) escaped.append('\\');
            escaped.append(character);
        }
        return escaped.toString();
    }

    @Override
    public KnowledgeIndexStatus getStatus() {
        KnowledgeIndexStatus restored = readRuntimeStatus();
        if (restored != null) status = restored;
        return status;
    }

    @Override
    public KnowledgeCurrentContent getCurrentContent() {
        if (documentMapper == null || versionMapper == null) {
            throw new ServiceException("知识库数据库不可用");
        }
        AgentKnowledgeDocument document = findConfiguredDocument();
        if (document == null || document.getPublishedVersionId() == null) {
            throw new ServiceException("当前知识库尚未发布稳定版本");
        }
        AgentKnowledgeVersion version = versionMapper.selectById(document.getPublishedVersionId());
        if (version == null || !StringUtils.hasText(version.getContent())) {
            throw new ServiceException("当前稳定知识库版本不存在或正文为空");
        }
        KnowledgeIndexStatus runtime = getStatus();
        // 灰度候选版本不改变稳定版本。本接口只允许读取 Redis 活动指针确认过的稳定版本，
        // 防止数据库已发布但应用尚未完成切换时把未实际生效的内容误报为线上内容。
        if (!runtime.active() || !runtime.manifestValid()
            || !Objects.equals(version.getId(), runtime.versionId())
            || !Objects.equals(version.getContentHash(), runtime.activeVersion())) {
            throw new ServiceException("当前稳定知识库索引未就绪");
        }
        return new KnowledgeCurrentContent(document.getId(), document.getDocumentKey(), version.getId(), version.getVersionNo(),
            version.getContentHash(), version.getContentLength(), version.getIndexStatus(), runtime.active(),
            runtime.rolloutPercent(), version.getContent());
    }

    @Override
    public synchronized void indexVersion(AgentKnowledgeVersion version) {
        indexVersionWithFailureMark(version, false);
    }

    /**
     * 任意入口的建索引失败都必须回写版本状态。这样启动自动入库失败后，后台无需依赖控制台日志
     * 也能识别失败版本；已存在的活动指针不会在这里被清除。
     */
    private void indexVersionWithFailureMark(AgentKnowledgeVersion version, boolean force) {
        try {
            indexVersionInternal(version, force);
        } catch (RuntimeException exception) {
            markIndexFailed(version, exception);
            throw exception;
        }
    }

    private synchronized void indexVersionInternal(AgentKnowledgeVersion version, boolean force) {
        if (version == null || !StringUtils.hasText(version.getContent())) throw new IllegalStateException("知识库版本内容为空");
        String lifecycleStatus = version.getStatus();
        String hash = version.getContentHash();
        if (!StringUtils.hasText(hash)) hash = sha256(version.getContent());
        String documentKey = RESOURCE_NAME.replace(".md", "");
        PreparedIndexData prepared = prepare(version.getContent(), RESOURCE_NAME, version.getDocumentId(), version.getId(), hash);
        String manifestKey = manifestKey(documentKey, version.getId(), hash);
        KnowledgeIndexManifest manifest = getManifest(manifestKey);
        if (force || manifestMismatch(manifest, documentKey, version.getDocumentId(), version.getId(), hash, prepared.documents()) != null) {
            indexInBatches(prepared.documents(), prepared.batchSize());
            manifest = new KnowledgeIndexManifest(documentKey, version.getDocumentId(), version.getId(), hash,
                prepared.documents().size(), Instant.now(),
                prepared.documents().stream().map(Document::getId).toList());
            redisCache.setCacheObject(manifestKey, manifest);
            // RedisTemplate 使用通用序列化器。写后立即回读能在启动阶段发现类型丢失、字段缺失
            // 或历史缓存残留，避免仅因数据库已标记 indexed 就把不可检索版本切为活动版本。
            manifest = getManifest(manifestKey, true);
        }
        String mismatch = manifestMismatch(manifest, documentKey, version.getDocumentId(), version.getId(), hash, prepared.documents());
        if (mismatch != null) {
            throw new IllegalStateException("知识库索引清单校验失败：versionId=" + version.getId()
                + "，manifestKey=" + manifestKey + "，原因=" + mismatch);
        }
        version.setContentHash(hash);
        version.setChunkCount(prepared.documents().size());
        version.setIndexStatus("indexed");
        if (!"published".equals(lifecycleStatus) && !"canary".equals(lifecycleStatus)) version.setStatus("indexed");
        version.setIndexName(properties.getRag().getVectorIndexName());
        version.setIndexPrefix(properties.getRag().getVectorPrefix());
        version.setIndexedAt(java.time.LocalDateTime.now());
        version.setErrorMessage(null);
        if (versionMapper != null) versionMapper.updateById(version);
        status = new KnowledgeIndexStatus(true, hash, prepared.documents().size(), Instant.now(), hash, 0, "indexed",
            version.getId(), true, false);
    }

    @Override
    public void activateVersion(AgentKnowledgeDocument document, AgentKnowledgeVersion version, int rolloutPercent) {
        if (version == null) throw new IllegalStateException("知识库版本不存在");
        String manifestError = manifestValidationError(version);
        if (manifestError != null) throw new IllegalStateException("知识库版本索引不完整：" + manifestError);
        String stable = version.getContentHash();
        Long stableId = version.getId();
        if (document.getPublishedVersionId() != null && !Objects.equals(document.getPublishedVersionId(), version.getId()) && versionMapper != null) {
            AgentKnowledgeVersion stableVersion = versionMapper.selectById(document.getPublishedVersionId());
            String stableManifestError = manifestValidationError(stableVersion);
            if (stableManifestError != null) throw new IllegalStateException("当前稳定版本索引不完整：" + stableManifestError);
            stable = stableVersion.getContentHash();
            stableId = stableVersion.getId();
        }
        // 100% 发布后候选版本成为稳定版本；灰度期间稳定版本始终保持不变。
        if (rolloutPercent >= 100) {
            stable = version.getContentHash();
            stableId = version.getId();
        }
        Map<String, Object> active = new HashMap<>();
        active.put("stableVersion", stable);
        active.put("stableVersionId", stableId);
        boolean hasCandidate = rolloutPercent > 0 && rolloutPercent < 100;
        active.put("candidateVersion", hasCandidate ? version.getContentHash() : "");
        if (hasCandidate) active.put("candidateVersionId", version.getId());
        active.put("rolloutPercent", rolloutPercent);
        String documentKey = StringUtils.hasText(document.getDocumentKey()) ? document.getDocumentKey() : RESOURCE_NAME.replace(".md", "");
        redisCache.setCacheObject(ACTIVE_KEY + ":" + documentKey, active);
        status = new KnowledgeIndexStatus(true, stable, version.getChunkCount() == null ? 0 : version.getChunkCount(), Instant.now(),
            version.getContentHash(), rolloutPercent, version.getIndexStatus(), version.getId(), true, true);
    }

    @Override
    public void deactivateVersion(AgentKnowledgeDocument document) {
        String documentKey = StringUtils.hasText(document.getDocumentKey()) ? document.getDocumentKey() : RESOURCE_NAME.replace(".md", "");
        redisCache.deleteObject(ACTIVE_KEY + ":" + documentKey);
        status = KnowledgeIndexStatus.notIndexed();
    }

    private AgentKnowledgeVersion requirePublishedVersion() {
        if (documentMapper == null || versionMapper == null) throw new IllegalStateException("knowledge database unavailable");
        AgentKnowledgeDocument document = findConfiguredDocument();
        if (document == null || document.getPublishedVersionId() == null) throw new IllegalStateException("当前知识库尚未启用可检索版本");
        AgentKnowledgeVersion version = versionMapper.selectById(document.getPublishedVersionId());
        if (version == null) throw new IllegalStateException("当前发布版本不存在");
        return version;
    }

    private AgentKnowledgeDocument findConfiguredDocument() {
        return documentMapper.selectOne(new LambdaQueryWrapper<AgentKnowledgeDocument>()
            .eq(AgentKnowledgeDocument::getDocumentKey, RESOURCE_NAME.replace(".md", ""))
            .last("LIMIT 1"));
    }

    private PreparedIndexData prepare(String markdown, String resourceName, Long documentId, Long versionId, String version) {
        AgentProperties.Rag rag = properties.getRag();
        List<KnowledgeChunk> chunks = AgentKnowledgeDocumentSplitter.split(
            markdown,
            resourceName,
            version,
            rag.getChunkSize(),
            rag.getChunkOverlap());
        List<Document> documents = chunks.stream()
            .map(chunk -> {
                Map<String, Object> metadata = new HashMap<>();
                metadata.put("source", resourceName);
                metadata.put("title", chunk.title());
                metadata.put("document_key", resourceName.replace(".md", ""));
                metadata.put("document_version", version);
                if (documentId != null) metadata.put("document_id", documentId);
                if (versionId != null) metadata.put("version_id", versionId);
                return new Document(chunk.id(), chunk.content(), metadata);
            })
            .toList();
        return new PreparedIndexData(version, documents, rag.getEmbeddingBatchSize());
    }

    private String manifestKey(String documentKey, Long versionId, String version) {
        // 更换向量索引或嵌入模型后，旧清单不能证明当前向量兼容；新键会触发当前发布版本重新向量化。
        return KnowledgeIndexManifestKeys.key(properties, documentKey, versionId, version);
    }

    private String manifestMismatch(KnowledgeIndexManifest manifest, String documentKey, Long documentId, Long versionId,
                                    String version, List<Document> documents) {
        if (manifest == null) return "Redis 中不存在索引清单";
        if (!Objects.equals(documentKey, manifest.getDocumentKey())) return "documentKey 不匹配";
        if (!Objects.equals(documentId, manifest.getDocumentId())) return "documentId 不匹配";
        if (!Objects.equals(versionId, manifest.getVersionId())) return "versionId 不匹配";
        if (!Objects.equals(version, manifest.documentVersion())) return "内容摘要不匹配";
        if (manifest.documentCount() != documents.size()) return "切片数量不匹配";
        if (!Objects.equals(manifest.documentIds(), documents.stream().map(Document::getId).toList())) return "切片 ID 不匹配";
        if (!vectorStoreSupport.allDocumentsExist(properties.getRag().getVectorPrefix(), manifest.documentIds())) {
            return "Redis 中存在缺失的向量切片";
        }
        return null;
    }

    private boolean isManifestValid(AgentKnowledgeVersion version) {
        return manifestValidationError(version) == null;
    }

    private String manifestValidationError(AgentKnowledgeVersion version) {
        if (version == null) return "版本不存在";
        if (!StringUtils.hasText(version.getContentHash())) return "内容摘要为空";
        if (!StringUtils.hasText(version.getContent())) return "正文为空";
        PreparedIndexData prepared = prepare(version.getContent(), RESOURCE_NAME, version.getDocumentId(), version.getId(), version.getContentHash());
        String key = manifestKey(RESOURCE_NAME.replace(".md", ""), version.getId(), version.getContentHash());
        String mismatch = manifestMismatch(getManifest(key), RESOURCE_NAME.replace(".md", ""), version.getDocumentId(), version.getId(), version.getContentHash(), prepared.documents());
        return mismatch == null ? null : "versionId=" + version.getId() + "，manifestKey=" + key + "，原因=" + mismatch;
    }

    private KnowledgeIndexManifest getManifest(String key) {
        return getManifest(key, false);
    }

    /**
     * 启动时读到历史错误类型的清单可按“缺失”处理并触发重建；新写入后则必须严格回读，
     * 否则说明当前 Redis 序列化链路不可用，不能把该版本继续标记为已索引。
     */
    private KnowledgeIndexManifest getManifest(String key, boolean failOnUnexpectedType) {
        Object cached = redisCache.getCacheObject(key);
        if (cached == null) return null;
        if (cached instanceof KnowledgeIndexManifest manifest) return manifest;
        if (!failOnUnexpectedType) return null;
        throw new IllegalStateException("知识库索引清单类型错误：manifestKey=" + key + "，实际类型=" + cached.getClass().getName());
    }

    private void markIndexFailed(AgentKnowledgeVersion version, RuntimeException exception) {
        if (version == null) return;
        version.setIndexStatus("failed");
        // 已发布或灰度中的版本仍可能是 Redis 活动指针所指向的稳定版本；索引重建失败时只标记
        // 索引状态，不能擅自改变其发布生命周期，避免后台误判为已下线并破坏既有回滚口径。
        if (!"published".equals(version.getStatus()) && !"canary".equals(version.getStatus())) {
            version.setStatus("failed");
        }
        String message = exception.getMessage();
        version.setErrorMessage(StringUtils.hasText(message) ? message.substring(0, Math.min(message.length(), 2000)) : "知识库索引失败");
        if (versionMapper != null) versionMapper.updateById(version);
    }

    @SuppressWarnings("unchecked")
    private KnowledgeIndexStatus readRuntimeStatus() {
        try {
            Map<String, Object> active = redisCache.getCacheObject(ACTIVE_KEY + ":" + RESOURCE_NAME.replace(".md", ""));
            if (active == null || !StringUtils.hasText(String.valueOf(active.get("stableVersion")))) return null;
            String stable = String.valueOf(active.get("stableVersion"));
            Long stableId = toLong(active.get("stableVersionId"));
            String documentKey = RESOURCE_NAME.replace(".md", "");
            KnowledgeIndexManifest manifest = getManifest(manifestKey(documentKey, stableId, stable));
            // 运行时至少核对清单身份、切片数量和 ID 集合；损坏清单不能证明当前版本可可靠检索。
            boolean valid = manifest != null
                && Objects.equals(documentKey, manifest.getDocumentKey())
                && Objects.equals(stableId, manifest.getVersionId())
                && Objects.equals(stable, manifest.documentVersion())
                && manifest.documentCount() > 0
                && manifest.documentIds() != null
                && manifest.documentIds().size() == manifest.documentCount()
                && new HashSet<>(manifest.documentIds()).size() == manifest.documentCount()
                && manifest.documentIds().stream().allMatch(StringUtils::hasText)
                && vectorStoreSupport.allDocumentsExist(properties.getRag().getVectorPrefix(), manifest.documentIds());
            return new KnowledgeIndexStatus(valid, stable, manifest == null ? 0 : manifest.documentCount(),
                manifest == null ? null : manifest.indexedAt(), stable,
                Integer.parseInt(String.valueOf(active.getOrDefault("rolloutPercent", 0))),
                valid ? "indexed" : "failed", stableId, valid, valid);
        } catch (RuntimeException exception) {
            log.warn("客服知识运行状态读取异常 requestContext={} failureType={}", retrievalRequestContext(), exception.getClass().getSimpleName());
            return null;
        }
    }

    private Long toLong(Object value) {
        if (value == null) return null;
        if (value instanceof Number number) return number.longValue();
        try { return Long.valueOf(String.valueOf(value)); } catch (NumberFormatException ignored) { return null; }
    }

    @SuppressWarnings("unchecked")
    private String resolveVersion(Long userId) {
        try {
            Map<String, Object> active = redisCache.getCacheObject(ACTIVE_KEY + ":" + RESOURCE_NAME.replace(".md", ""));
            if (active == null) return null;
            Object stableVersion = active.get("stableVersion");
            return stableVersion == null ? null : String.valueOf(stableVersion);
        } catch (RuntimeException exception) {
            log.warn("客服知识活动版本读取故障 requestContext={} reason=active_version_read_error failureType={}",
                retrievalRequestContext(), exception.getClass().getSimpleName());
            throw new IllegalStateException("客服知识活动版本读取失败", exception);
        }
    }

    /**
     * 按嵌入模型单批上限分批写入向量库，避免一次性提交超出供应商限制。
     */
    private void indexInBatches(List<Document> documents, int batchSize) {
        if (batchSize <= 0) {
            throw new IllegalStateException("知识库向量化批次大小必须大于 0");
        }
        for (int start = 0; start < documents.size(); start += batchSize) {
            int end = Math.min(start + batchSize, documents.size());
            vectorStore.add(documents.subList(start, end));
        }
    }

    private String sha256(String content) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder();
            for (byte value : bytes) {
                result.append(String.format("%02x", value));
            }
            return result.toString();
        } catch (Exception exception) {
            throw new IllegalStateException("无法生成知识文档版本", exception);
        }
    }

    private record PreparedIndexData(String version, List<Document> documents, int batchSize) {
    }

    private record CachedKnowledgeContent(String version, String content) {
    }
}
