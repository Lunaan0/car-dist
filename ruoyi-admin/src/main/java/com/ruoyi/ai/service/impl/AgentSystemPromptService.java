package com.ruoyi.ai.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.ai.config.AgentProperties;
import com.ruoyi.ai.entity.po.AgentSystemPromptConfig;
import com.ruoyi.ai.entity.po.AgentSystemPromptOperationLog;
import com.ruoyi.ai.entity.po.AgentSystemPromptVersion;
import com.ruoyi.ai.mapper.AgentSystemPromptConfigMapper;
import com.ruoyi.ai.mapper.AgentSystemPromptOperationLogMapper;
import com.ruoyi.ai.mapper.AgentSystemPromptVersionMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

/** 系统提示词版本、审核、生效指针与操作审计。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentSystemPromptService {
    public static final String PROMPT_KEY = "customer-service-system-prompt";
    private static final String PROMPT_NAME = "AI 客服系统提示词";
    private static final String DRAFT = "draft";
    private static final String REVIEWING = "reviewing";
    private static final String PUBLISHED = "published";
    private static final int MAX_CONTENT_LENGTH = 200_000;

    private final AgentSystemPromptConfigMapper configMapper;
    private final AgentSystemPromptVersionMapper versionMapper;
    private final AgentSystemPromptOperationLogMapper operationLogMapper;
    private final AgentProperties agentProperties;

    /** 首次部署时从 classpath 初始化 V1；已有生效版本时永不覆盖后台维护内容。 */
    @Transactional(rollbackFor = Exception.class)
    public void ensureInitialVersion() {
        configMapper.insertIfAbsent(PROMPT_KEY, PROMPT_NAME, "system");
        AgentSystemPromptConfig config = configMapper.selectForUpdate(PROMPT_KEY);
        if (config == null) {
            throw new ServiceException("系统提示词配置初始化失败");
        }
        AgentSystemPromptVersion active = config.getActiveVersionId() == null
            ? null : versionMapper.selectById(config.getActiveVersionId());
        if (active != null && PROMPT_KEY.equals(active.getPromptKey())) {
            return;
        }

        String content = agentProperties.getSystemPromptSource();
        validateContent(content);
        AgentSystemPromptVersion initial = new AgentSystemPromptVersion();
        initial.setPromptKey(PROMPT_KEY);
        initial.setVersionNo(versionMapper.selectNextVersionNo(PROMPT_KEY));
        initial.setContent(content);
        initial.setContentHash(sha256(content));
        initial.setContentLength(content.length());
        initial.setStatus(PUBLISHED);
        initial.setPublishedAt(LocalDateTime.now());
        initial.setCreateBy("system");
        initial.setUpdateBy("system");
        versionMapper.insert(initial);

        Long previousVersionId = config.getActiveVersionId();
        config.setActiveVersionId(initial.getId());
        config.setUpdateBy("system");
        configMapper.updateById(config);
        recordOperation("bootstrap", initial.getId(), "success", previousVersionId, initial.getId(),
            null, summarize(initial), null);
        log.info("AI 客服系统提示词已初始化，versionNo={}", initial.getVersionNo());
    }

    /** 每次模型调用读取一次当前指针，发布后新请求无需重启即可使用新版本。 */
    public String getActiveContent() {
        AgentSystemPromptVersion active = getCurrentVersion();
        if (active == null || !StringUtils.hasText(active.getContent())) {
            log.warn("AI 客服系统提示词当前版本缺失，回退读取 classpath 资源，promptKey={}", PROMPT_KEY);
            return agentProperties.getSystemPrompt();
        }
        return active.getContent();
    }

    public AgentSystemPromptVersion getCurrentVersion() {
        AgentSystemPromptConfig config = configMapper.selectById(PROMPT_KEY);
        if (config == null || config.getActiveVersionId() == null) {
            return null;
        }
        AgentSystemPromptVersion version = versionMapper.selectById(config.getActiveVersionId());
        return version != null && PROMPT_KEY.equals(version.getPromptKey()) ? version : null;
    }

    public List<AgentSystemPromptVersion> listVersions() {
        return versionMapper.selectSummaries(PROMPT_KEY);
    }

    public AgentSystemPromptVersion getVersion(Long versionId) {
        return requirePromptVersion(versionMapper.selectById(versionId));
    }

    public List<AgentSystemPromptOperationLog> listOperationLogs() {
        return operationLogMapper.selectList(new LambdaQueryWrapper<AgentSystemPromptOperationLog>()
            .eq(AgentSystemPromptOperationLog::getPromptKey, PROMPT_KEY)
            .orderByDesc(AgentSystemPromptOperationLog::getId));
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentSystemPromptVersion createDraft() {
        AgentSystemPromptConfig config = lockConfig();
        AgentSystemPromptVersion source = config.getActiveVersionId() == null
            ? null : versionMapper.selectById(config.getActiveVersionId());
        if (source == null || !PROMPT_KEY.equals(source.getPromptKey())) {
            throw new ServiceException("当前没有可复制的生效提示词版本");
        }

        AgentSystemPromptVersion draft = new AgentSystemPromptVersion();
        draft.setPromptKey(PROMPT_KEY);
        draft.setVersionNo(versionMapper.selectNextVersionNo(PROMPT_KEY));
        draft.setSourceVersionId(source.getId());
        draft.setContent(source.getContent());
        draft.setContentHash(source.getContentHash());
        draft.setContentLength(source.getContentLength());
        draft.setStatus(DRAFT);
        draft.setCreateBy(operatorName());
        draft.setUpdateBy(operatorName());
        versionMapper.insert(draft);
        recordOperation("create_draft", draft.getId(), "success", source.getId(), draft.getId(),
            summarize(source), summarize(draft), null);
        return draft;
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentSystemPromptVersion updateDraft(Long versionId, String content) {
        AgentSystemPromptVersion draft = lockVersion(versionId);
        requireStatus(draft, DRAFT);
        validateContent(content);
        String before = summarize(draft);
        draft.setContent(content);
        draft.setContentHash(sha256(content));
        draft.setContentLength(content.length());
        draft.setUpdateBy(operatorName());
        versionMapper.updateById(draft);
        recordOperation("update_draft", draft.getId(), "success", draft.getSourceVersionId(), draft.getId(),
            before, summarize(draft), null);
        return draft;
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentSystemPromptVersion submit(Long versionId) {
        AgentSystemPromptVersion draft = lockVersion(versionId);
        requireStatus(draft, DRAFT);
        validateContent(draft.getContent());
        String before = summarize(draft);
        draft.setStatus(REVIEWING);
        draft.setSubmittedBy(operatorId());
        draft.setSubmittedAt(LocalDateTime.now());
        draft.setReviewedBy(null);
        draft.setReviewOpinion(null);
        draft.setReviewedAt(null);
        draft.setUpdateBy(operatorName());
        versionMapper.updateById(draft);
        recordOperation("submit", draft.getId(), "success", draft.getSourceVersionId(), draft.getId(),
            before, summarize(draft), null);
        return draft;
    }

    /** 审核通过和切换生效指针在同一事务内完成，避免页面显示已通过但运行时仍读旧版本。 */
    @Transactional(rollbackFor = Exception.class)
    public AgentSystemPromptVersion approve(Long versionId, String opinion) {
        AgentSystemPromptConfig config = lockConfig();
        AgentSystemPromptVersion version = lockVersion(versionId);
        requireStatus(version, REVIEWING);
        Long previousVersionId = config.getActiveVersionId();
        String before = summarize(version);
        LocalDateTime now = LocalDateTime.now();
        version.setStatus(PUBLISHED);
        version.setReviewedBy(operatorId());
        version.setReviewOpinion(normalizeOpinion(opinion));
        version.setReviewedAt(now);
        version.setPublishedAt(now);
        version.setUpdateBy(operatorName());
        versionMapper.updateById(version);

        config.setActiveVersionId(version.getId());
        config.setUpdateBy(operatorName());
        configMapper.updateById(config);
        recordOperation("approve_publish", version.getId(), "success", previousVersionId, version.getId(),
            before, summarize(version), null);
        return version;
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentSystemPromptVersion reject(Long versionId, String opinion) {
        AgentSystemPromptVersion version = lockVersion(versionId);
        requireStatus(version, REVIEWING);
        String before = summarize(version);
        version.setStatus(DRAFT);
        version.setReviewedBy(operatorId());
        version.setReviewOpinion(normalizeOpinion(opinion));
        version.setReviewedAt(LocalDateTime.now());
        version.setUpdateBy(operatorName());
        versionMapper.updateById(version);
        recordOperation("reject", version.getId(), "success", version.getSourceVersionId(), version.getId(),
            before, summarize(version), null);
        return version;
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentSystemPromptVersion rollback(Long versionId) {
        AgentSystemPromptConfig config = lockConfig();
        AgentSystemPromptVersion target = lockVersion(versionId);
        requireStatus(target, PUBLISHED);
        Long previousVersionId = config.getActiveVersionId();
        if (Objects.equals(previousVersionId, target.getId())) {
            throw new ServiceException("该提示词版本当前已生效");
        }
        AgentSystemPromptVersion previous = previousVersionId == null ? null : versionMapper.selectById(previousVersionId);
        config.setActiveVersionId(target.getId());
        config.setUpdateBy(operatorName());
        configMapper.updateById(config);
        recordOperation("rollback", target.getId(), "success", previousVersionId, target.getId(),
            summarize(previous), summarize(target), null);
        return target;
    }

    private AgentSystemPromptConfig lockConfig() {
        AgentSystemPromptConfig config = configMapper.selectForUpdate(PROMPT_KEY);
        if (config == null) {
            throw new ServiceException("系统提示词配置不存在，请重新启动应用完成初始化");
        }
        return config;
    }

    private AgentSystemPromptVersion lockVersion(Long versionId) {
        return requirePromptVersion(versionMapper.selectForUpdate(versionId));
    }

    private AgentSystemPromptVersion requirePromptVersion(AgentSystemPromptVersion version) {
        if (version == null || !PROMPT_KEY.equals(version.getPromptKey())) {
            throw new ServiceException("系统提示词版本不存在");
        }
        return version;
    }

    private void requireStatus(AgentSystemPromptVersion version, String expected) {
        if (!expected.equals(version.getStatus())) {
            throw new ServiceException("当前提示词版本状态不允许此操作");
        }
    }

    private void validateContent(String content) {
        if (!StringUtils.hasText(content)) {
            throw new ServiceException("系统提示词不能为空");
        }
        if (content.length() > MAX_CONTENT_LENGTH) {
            throw new ServiceException("系统提示词不能超过 200000 个字符");
        }
    }

    private String normalizeOpinion(String opinion) {
        if (opinion == null) return null;
        if (opinion.length() > 2000) throw new ServiceException("审核意见不能超过 2000 个字符");
        return opinion;
    }

    private String sha256(String content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new ServiceException("无法生成系统提示词版本摘要");
        }
    }

    private String summarize(AgentSystemPromptVersion version) {
        return version == null ? null : version.getStatus() + ":" + version.getContentHash() + ":" + version.getContentLength();
    }

    private void recordOperation(String type, Long versionId, String result, Long beforeVersionId,
                                 Long afterVersionId, String before, String after, String error) {
        AgentSystemPromptOperationLog logEntry = new AgentSystemPromptOperationLog();
        logEntry.setPromptKey(PROMPT_KEY);
        logEntry.setVersionId(versionId);
        logEntry.setOperationType(type);
        logEntry.setOperationResult(result);
        logEntry.setBeforeVersionId(beforeVersionId);
        logEntry.setAfterVersionId(afterVersionId);
        logEntry.setBeforeSummary(before);
        logEntry.setAfterSummary(after);
        logEntry.setErrorMessage(error);
        logEntry.setOperatorId(operatorId());
        logEntry.setOperatorName(operatorName());
        logEntry.setCreateBy(operatorName());
        logEntry.setUpdateBy(operatorName());
        operationLogMapper.insert(logEntry);
    }

    private Long operatorId() {
        try {
            return SecurityUtils.getUserId();
        } catch (RuntimeException exception) {
            return 0L;
        }
    }

    private String operatorName() {
        try {
            return SecurityUtils.getUsername();
        } catch (RuntimeException exception) {
            return "system";
        }
    }
}
