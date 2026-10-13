package com.ruoyi.ai.controller;

import com.ruoyi.ai.service.IAgentChatService;
import com.ruoyi.ai.service.IAgentConversationService;
import com.ruoyi.ai.utils.AgentConversationLock;
import com.ruoyi.ai.service.IHumanCustomerService;
import com.ruoyi.ai.entity.dto.AgentChatRequestDTO;
import com.ruoyi.ai.entity.domain.KnowledgeFragment;
import com.ruoyi.ai.entity.vo.AgentChatVO;
import com.ruoyi.ai.entity.vo.AgentStreamResponseVO;
import com.ruoyi.ai.entity.vo.AgentTodayConversationVO;
import static com.ruoyi.server.utils.AppSecurityUtils.getRequiredDistUserId;
import com.ruoyi.common.core.domain.Result;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.SignalType;
import reactor.util.retry.Retry;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/** 智能助手基础连通性测试接口。 */
@Slf4j
@Tag(name = "智能助手", description = "智能助手基础对话接口")
@RestController
@RequestMapping("/app/agent")
public class AgentChatController {

    private static final int MAX_MESSAGE_LENGTH = 2000;
    private static final String HUMAN_HANDOFF_CONTENT = "已为您转接人工客服，请稍候。";

    private final IAgentChatService agentChatService;
    private final IAgentConversationService conversationService;
    private final AgentConversationLock conversationLock;
    private final IHumanCustomerService humanCustomerService;

    public AgentChatController(IAgentChatService agentChatService,
                               IAgentConversationService conversationService,
                               AgentConversationLock conversationLock,
                               IHumanCustomerService humanCustomerService) {
        this.agentChatService = agentChatService;
        this.conversationService = conversationService;
        this.conversationLock = conversationLock;
        this.humanCustomerService = humanCustomerService;
    }

    /**
     * 保留完整回复兼容接口供旧客户端使用；原生 App 的 AI 客服页面必须调用下方 SSE 接口。
     * 每次请求仍复用一致的会话打开、上下文恢复和消息落库流程。
     */
    @PostMapping("/chat")
    public Result<AgentChatVO> chat(@RequestBody AgentChatRequestDTO request) {
        String message = request == null ? null : request.message();
        String conversationId = request == null ? null : request.conversationId();
        validateRequest(message, conversationId);

        Long userId = getRequiredDistUserId();
        String requestTraceId = UUID.randomUUID().toString();
        AgentConversationLock.LockHandle lock = conversationLock.acquireUserConversation(userId);
        IAgentConversationService.ConversationTurn turn = null;
        try {
            turn = conversationService.openTurn(userId, conversationId, message);
            String simpleReply = agentChatService.simpleGreetingResponse(message);
            if (simpleReply != null) {
                conversationService.completeAssistant(turn.conversationId(), userId, turn.userMessageId(),
                    turn.assistantMessageId(), simpleReply);
                return Result.success(AgentChatVO.ai(turn.conversationId(), simpleReply));
            }
            boolean explicitHandoff = agentChatService.isExplicitHumanHandoff(message);
            List<KnowledgeFragment> knowledge = List.of();
            RuntimeException retrievalFailure = null;
            long retrievalStartedAt = System.nanoTime();
            if (!explicitHandoff) {
                try {
                    List<KnowledgeFragment> retrieved = retrieveKnowledgeForTurn(requestTraceId, turn, message);
                    knowledge = retrieved == null ? List.of() : retrieved;
                } catch (RuntimeException exception) {
                    retrievalFailure = exception;
                    logKnowledgeRetrievalFailure("POST", requestTraceId, message, turn, exception, retrievalStartedAt);
                }
            } else {
                logKnowledgeDecision("POST", requestTraceId, message, turn, true, List.of(), retrievalStartedAt);
            }
            if (!explicitHandoff && retrievalFailure == null) {
                logKnowledgeDecision("POST", requestTraceId, message, turn, false, knowledge, retrievalStartedAt);
            }
            if (explicitHandoff || retrievalFailure != null || knowledge.isEmpty()) {
                var humanSession = humanCustomerService.createOrReuseForOwner(userId, turn.conversationId(), message, null);
                conversationService.completeAssistant(turn.conversationId(), userId, turn.userMessageId(),
                    turn.assistantMessageId(), HUMAN_HANDOFF_CONTENT);
                if (retrievalFailure != null) {
                    logKnowledgeHandoffTerminal("POST", requestTraceId, turn, "retrieval_error");
                }
                return Result.success(AgentChatVO.handoff(turn.conversationId(), HUMAN_HANDOFF_CONTENT, humanSession.id()));
            }
            // 模型内部仍按流式生成；这里汇总后返回，兼容 uni.request 的普通 JSON 响应能力。
            String content = agentChatService.streamChat(message, turn.context(), turn.profile(), turn.memorySummary(), knowledge)
                .timeout(Duration.ofSeconds(30))
                // 普通接口没有已输出片段，模型连接抖动时允许进行一次短暂重试。
                .retryWhen(Retry.backoff(1, Duration.ofMillis(500)).filter(this::isRetryableModelTransportFailure))
                .collectList()
                .map(parts -> String.join("", parts))
                .block();
            if (content == null || content.isBlank()) {
                conversationService.failAssistant(turn.conversationId(), userId, turn.userMessageId(),
                    turn.assistantMessageId(), "");
                throw new com.ruoyi.common.exception.ServiceException("智能客服暂时没有返回有效内容，请稍后重试");
            }
            conversationService.completeAssistant(turn.conversationId(), userId, turn.userMessageId(),
                turn.assistantMessageId(), content);
            return Result.success(AgentChatVO.ai(turn.conversationId(), content));
        } catch (RuntimeException exception) {
            if (turn != null && isModelFailure(exception)) {
                try {
                    var humanSession = humanCustomerService.createOrReuseForOwner(userId, turn.conversationId(), message, null);
                    conversationService.completeAssistant(turn.conversationId(), userId, turn.userMessageId(),
                        turn.assistantMessageId(), HUMAN_HANDOFF_CONTENT);
                    return Result.success(AgentChatVO.handoff(turn.conversationId(), HUMAN_HANDOFF_CONTENT, humanSession.id()));
                } catch (RuntimeException handoffException) {
                    conversationService.failAssistant(turn.conversationId(), userId, turn.userMessageId(),
                        turn.assistantMessageId(), "");
                    throw handoffException;
                }
            }
            if (turn != null) {
                conversationService.failAssistant(turn.conversationId(), userId, turn.userMessageId(),
                    turn.assistantMessageId(), "");
            }
            throw exception;
        } finally {
            releaseLock(lock);
        }
    }

    /**
     * 客户端按片段接收模型输出。RAG 检索会在订阅流前完成，保证同一轮回答始终使用同一批知识上下文。
     */
    @GetMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE + ";charset=UTF-8")
    public Flux<ServerSentEvent<AgentStreamResponseVO>> stream(@RequestParam String message,
                                                               @RequestParam(required = false) String conversationId,
                                                               @RequestParam(required = false) String traceId,
                                                               HttpServletResponse response) {
        String requestTraceId = traceId != null && traceId.matches("[A-Za-z0-9_-]{1,64}")
            ? traceId : UUID.randomUUID().toString();
        // 禁止浏览器缓存或 Nginx 代理缓冲 SSE，否则客户端只会在模型结束后一次性收到答案。
        response.setHeader("Cache-Control", "no-cache, no-transform");
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader("X-Chat-Trace-Id", requestTraceId);
        final Long userId;
        try {
            validateRequest(message, conversationId);
            /*
             * AppTokenFilter 会在请求结束时清理线程安全上下文。用户身份必须在返回响应式流之前捕获，
             * 后续异步订阅只传递已校验的用户 ID，不能再次依赖 ThreadLocal SecurityContext。
             */
            userId = getRequiredDistUserId();
        } catch (RuntimeException exception) {
            return Flux.just(ServerSentEvent.builder(
                AgentStreamResponseVO.error(resolveRequestErrorMessage(exception), conversationId)).event("error").build());
        }
        return Flux.defer(() -> {
            // 用户维度锁覆盖“查询或创建当天会话”以及整个 SSE 生命周期，避免多设备首问产生重复会话。
            AgentConversationLock.LockHandle lock = conversationLock.acquireUserConversation(userId);
            IAgentConversationService.ConversationTurn turn;
            try {
                turn = conversationService.openTurn(userId, conversationId, message);
            } catch (RuntimeException exception) {
                releaseLock(lock);
                return Flux.error(exception);
            }
            String simpleReply = agentChatService.simpleGreetingResponse(message);
            if (simpleReply != null) {
                try {
                    log.info("客服固定回复 traceId={} conversationId={} userMessageId={} assistantMessageId={} responseType=greeting",
                        requestTraceId, turn.conversationId(), turn.userMessageId(), turn.assistantMessageId());
                    conversationService.completeAssistant(turn.conversationId(), userId, turn.userMessageId(),
                        turn.assistantMessageId(), simpleReply);
                    return Flux.just(ServerSentEvent.builder(AgentStreamResponseVO.complete(simpleReply,
                        turn.conversationId(), turn.assistantMessageId())).event("complete").build());
                } catch (RuntimeException exception) {
                    conversationService.failAssistant(turn.conversationId(), userId, turn.userMessageId(),
                        turn.assistantMessageId(), "");
                    releaseLock(lock);
                    return Flux.error(exception);
                } finally {
                    releaseLock(lock);
                }
            }
            boolean explicitHandoff = false;
            List<KnowledgeFragment> knowledge = List.of();
            RuntimeException retrievalFailure = null;
            long retrievalStartedAt = System.nanoTime();
            try {
                explicitHandoff = agentChatService.isExplicitHumanHandoff(message);
                if (!explicitHandoff) {
                    try {
                        List<KnowledgeFragment> retrieved = retrieveKnowledgeForTurn(requestTraceId, turn, message);
                        knowledge = retrieved == null ? List.of() : retrieved;
                    } catch (RuntimeException exception) {
                        retrievalFailure = exception;
                    }
                }
            } catch (RuntimeException exception) {
                log.warn("客服检索前置判断异常 traceId={} conversationId={} userMessageId={} assistantMessageId={} failureType={}",
                    requestTraceId, turn.conversationId(), turn.userMessageId(), turn.assistantMessageId(),
                    exception.getClass().getSimpleName());
                conversationService.failAssistant(turn.conversationId(), userId, turn.userMessageId(),
                    turn.assistantMessageId(), "");
                releaseLock(lock);
                return Flux.just(ServerSentEvent.builder(AgentStreamResponseVO.error(
                    "智能客服暂时无法响应，请稍后重试", turn.conversationId(), turn.assistantMessageId()))
                    .event("error").build());
            }
            if (retrievalFailure == null) {
                logKnowledgeDecision("SSE", requestTraceId, message, turn, explicitHandoff, knowledge, retrievalStartedAt);
            } else {
                logKnowledgeRetrievalFailure("SSE", requestTraceId, message, turn, retrievalFailure, retrievalStartedAt);
            }
            boolean requiresHumanHandoff = explicitHandoff || retrievalFailure != null || knowledge.isEmpty();
            if (requiresHumanHandoff) {
                try {
                    var humanSession = humanCustomerService.createOrReuseForOwner(userId, turn.conversationId(), message, null);
                    conversationService.completeAssistant(turn.conversationId(), userId, turn.userMessageId(),
                        turn.assistantMessageId(), HUMAN_HANDOFF_CONTENT);
                    if (retrievalFailure != null) {
                        logKnowledgeHandoffTerminal("SSE", requestTraceId, turn, "retrieval_error");
                    }
                    return Flux.just(ServerSentEvent.builder(
                        AgentStreamResponseVO.handoff(HUMAN_HANDOFF_CONTENT, turn.conversationId(), humanSession.id(),
                            turn.assistantMessageId()))
                        .event("human_handoff").build());
                } catch (RuntimeException exception) {
                    conversationService.failAssistant(turn.conversationId(), userId, turn.userMessageId(),
                        turn.assistantMessageId(), "");
                    return Flux.error(exception);
                } finally {
                    releaseLock(lock);
                }
            }
            final List<KnowledgeFragment> resolvedKnowledge = knowledge;
            StringBuilder answer = new StringBuilder();
            AtomicBoolean terminalStateSaved = new AtomicBoolean(false);
            AtomicLong sequence = new AtomicLong(0L);
            AtomicLong previousChunkAt = new AtomicLong(System.nanoTime());
            long modelStreamStartedAt = System.nanoTime();
            // 延迟创建模型流，保证模型客户端在订阅阶段抛出的异常也能进入统一状态收尾和锁释放逻辑。
            return Flux.defer(() -> {
                    log.info("客服模型流开始 traceId={} conversationId={} userMessageId={} assistantMessageId={} knowledgeVersion={}",
                        requestTraceId, turn.conversationId(), turn.userMessageId(), turn.assistantMessageId(),
                        resolvedKnowledge.isEmpty() ? null : resolvedKnowledge.get(0).documentVersion());
                    return agentChatService.streamChat(
                        message, turn.context(), turn.profile(), turn.memorySummary(), resolvedKnowledge);
                })
                .timeout(Duration.ofSeconds(30))
                /*
                 * 只允许在模型尚未输出任何片段时重试。流式输出一旦已经交给客户端，再重试会造成重复文本；
                 * 此时应直接转人工，让业务员继续确认问题而不是让车主看到不完整的 AI 回答。
                 */
                .retryWhen(Retry.backoff(1, Duration.ofMillis(500))
                    .filter(exception -> answer.isEmpty() && isRetryableModelTransportFailure(exception)))
                // 30 秒没有新的可见文本时转人工；超时不重试，避免无输出时重复等待。
                .filter(content -> content != null && !content.isEmpty()
                   && !"[DONE]".equalsIgnoreCase(content.trim()))
                .map(content -> {
                    long now = System.nanoTime();
                    long chunkSequence = sequence.incrementAndGet();
                    long elapsedMs = (now - modelStreamStartedAt) / 1_000_000L;
                    long gapMs = (now - previousChunkAt.getAndSet(now)) / 1_000_000L;
                    if (chunkSequence == 1) {
                        log.info("客服模型首片段 traceId={} conversationId={} userMessageId={} assistantMessageId={} sequence={} firstChunkMs={} contentLength={}",
                            requestTraceId, turn.conversationId(), turn.userMessageId(), turn.assistantMessageId(), chunkSequence,
                            elapsedMs, content.length());
                    } else {
                        log.debug("客服模型片段 traceId={} conversationId={} userMessageId={} assistantMessageId={} sequence={} elapsedMs={} gapMs={} contentLength={}",
                            requestTraceId, turn.conversationId(), turn.userMessageId(), turn.assistantMessageId(), chunkSequence,
                            elapsedMs, gapMs, content.length());
                    }
                    answer.append(content);
                    log.debug("客服 SSE 事件发送 traceId={} conversationId={} userMessageId={} assistantMessageId={} sequence={} contentLength={}",
                        requestTraceId, turn.conversationId(), turn.userMessageId(), turn.assistantMessageId(), chunkSequence,
                        content.length());
                    return ServerSentEvent.builder(AgentStreamResponseVO.delta(content, turn.conversationId(),
                        turn.assistantMessageId(), chunkSequence)).event("message").build();
                })
                // 正常完成事件携带完整正文；即使 App 没有收到分块回调，也能恢复最终答案。
                .doOnComplete(() -> {
                    String completedContent = answer.toString();
                    if (completedContent.isBlank()) {
                        conversationService.failAssistant(turn.conversationId(), userId, turn.userMessageId(),
                            turn.assistantMessageId(), "");
                    } else {
                        conversationService.completeAssistant(turn.conversationId(), userId, turn.userMessageId(),
                            turn.assistantMessageId(), completedContent);
                    }
                    terminalStateSaved.set(true);
                    log.info("客服模型流完成 traceId={} conversationId={} userMessageId={} assistantMessageId={} chunkCount={} totalMs={} contentLength={}",
                        requestTraceId, turn.conversationId(), turn.userMessageId(), turn.assistantMessageId(), sequence.get(),
                        (System.nanoTime() - modelStreamStartedAt) / 1_000_000L, completedContent.length());
                })
                .concatWith(Mono.defer(() -> {
                    String completedContent = answer.toString();
                    if (completedContent.isBlank()) {
                        return Mono.just(ServerSentEvent.builder(AgentStreamResponseVO.error(
                            "智能客服暂时没有返回有效内容，请稍后重试", turn.conversationId(), turn.assistantMessageId()))
                            .event("error").build());
                    }
                    return Mono.just(ServerSentEvent.builder(AgentStreamResponseVO.complete(completedContent,
                        turn.conversationId(), turn.assistantMessageId())).event("complete").build());
                }))
                .onErrorResume(exception -> {
                    if (isClientDisconnect(exception)) {
                        if (terminalStateSaved.compareAndSet(false, true)) {
                            conversationService.cancelAssistant(turn.conversationId(), userId, turn.userMessageId(),
                                turn.assistantMessageId(), answer.toString());
                        }
                        log.info("客服流客户端断开 traceId={} conversationId={} userMessageId={} assistantMessageId={} chunkCount={} partialLength={} failureType={}",
                            requestTraceId, turn.conversationId(), turn.userMessageId(), turn.assistantMessageId(), sequence.get(),
                            answer.length(), exception.getClass().getSimpleName());
                        return Flux.empty();
                    }
                    if (isModelFailure(exception)) {
                        log.warn("客服模型调用失败并转人工 traceId={} conversationId={} userMessageId={} assistantMessageId={} chunkCount={} partialLength={} failureType={} failureCategory={}",
                            requestTraceId, turn.conversationId(), turn.userMessageId(), turn.assistantMessageId(), sequence.get(),
                            answer.length(), exception.getClass().getSimpleName(), classifyModelFailure(exception));
                        try {
                            var humanSession = humanCustomerService.createOrReuseForOwner(userId, turn.conversationId(), message, null);
                            conversationService.completeAssistant(turn.conversationId(), userId, turn.userMessageId(),
                                turn.assistantMessageId(), HUMAN_HANDOFF_CONTENT);
                            terminalStateSaved.set(true);
                            return Flux.just(ServerSentEvent.builder(
                                AgentStreamResponseVO.handoff(HUMAN_HANDOFF_CONTENT, turn.conversationId(), humanSession.id(),
                                    turn.assistantMessageId()))
                                .event("human_handoff").build());
                        } catch (RuntimeException handoffException) {
                            log.error("客服模型故障后人工接入失败 traceId={} conversationId={} userMessageId={} assistantMessageId={} failureType={}",
                                requestTraceId, turn.conversationId(), turn.userMessageId(), turn.assistantMessageId(),
                                handoffException.getClass().getSimpleName());
                            if (terminalStateSaved.compareAndSet(false, true)) {
                                conversationService.failAssistant(turn.conversationId(), userId, turn.userMessageId(),
                                    turn.assistantMessageId(), answer.toString());
                            }
                            return Flux.just(ServerSentEvent.builder(
                                AgentStreamResponseVO.error("人工客服暂时无法接入，请稍后重试", turn.conversationId(),
                                    turn.assistantMessageId()))
                                .event("error").build());
                        }
                    }
                    if (terminalStateSaved.compareAndSet(false, true)) {
                        conversationService.failAssistant(turn.conversationId(), userId, turn.userMessageId(),
                            turn.assistantMessageId(), answer.toString());
                    }
                    log.error("客服流处理异常 traceId={} conversationId={} userMessageId={} assistantMessageId={} chunkCount={} partialLength={} failureType={}",
                        requestTraceId, turn.conversationId(), turn.userMessageId(), turn.assistantMessageId(), sequence.get(),
                        answer.length(), exception.getClass().getSimpleName());
                    return Flux.just(ServerSentEvent.builder(AgentStreamResponseVO.error("智能客服暂时无法响应，请稍后重试",
                        turn.conversationId(), turn.assistantMessageId())).event("error").build());
                })
                .doFinally(signalType -> {
                    try {
                        if (signalType == SignalType.CANCEL) {
                            log.info("客服 SSE 订阅取消 traceId={} conversationId={} userMessageId={} assistantMessageId={} chunkCount={} partialLength={}",
                                requestTraceId, turn.conversationId(), turn.userMessageId(), turn.assistantMessageId(),
                                sequence.get(), answer.length());
                            if (terminalStateSaved.compareAndSet(false, true)) {
                                conversationService.cancelAssistant(turn.conversationId(), userId, turn.userMessageId(),
                                    turn.assistantMessageId(), answer.toString());
                            }
                        }
                    } finally {
                        // 无论取消状态落库是否成功，都必须释放分布式锁，避免会话被阻塞到 TTL 到期。
                        releaseLock(lock);
                    }
                });
        }).onErrorResume(exception -> {
            if (isClientDisconnect(exception)) {
                return Flux.empty();
            }
            log.error("客服 SSE 请求建立失败 traceId={} conversationId={} failureType={}", requestTraceId, conversationId,
                exception.getClass().getSimpleName());
            return Flux.just(ServerSentEvent.builder(AgentStreamResponseVO.error(
                resolveRequestErrorMessage(exception), conversationId)).event("error").build());
        });
    }

    /** 在写入消息和调用模型前拒绝空问题、超长问题与非法会话标识。 */
    private void validateRequest(String message, String conversationId) {
        if (message == null || message.isBlank()) {
            throw new com.ruoyi.common.exception.ServiceException("请输入需要咨询的问题");
        }
        if (message.length() > MAX_MESSAGE_LENGTH) {
            throw new com.ruoyi.common.exception.ServiceException("咨询内容不能超过 " + MAX_MESSAGE_LENGTH + " 个字符");
        }
        if (conversationId != null && !conversationId.isBlank()) {
            try {
                UUID.fromString(conversationId);
            } catch (IllegalArgumentException exception) {
                throw new com.ruoyi.common.exception.ServiceException("会话标识格式不正确");
            }
        }
    }

    private String resolveRequestErrorMessage(Throwable exception) {
        if (exception instanceof com.ruoyi.common.exception.ServiceException
            && exception.getMessage() != null && !exception.getMessage().isBlank()) {
            return exception.getMessage();
        }
        return "智能客服请求处理失败，请稍后重试";
    }

    private List<KnowledgeFragment> retrieveKnowledgeForTurn(String traceId,
                                                              IAgentConversationService.ConversationTurn turn,
                                                              String message) {
        String previousTraceId = MDC.get("agentTraceId");
        String previousConversationId = MDC.get("agentConversationId");
        String previousUserMessageId = MDC.get("agentUserMessageId");
        String previousAssistantMessageId = MDC.get("agentAssistantMessageId");
        MDC.put("agentTraceId", traceId);
        MDC.put("agentConversationId", turn.conversationId());
        MDC.put("agentUserMessageId", String.valueOf(turn.userMessageId()));
        MDC.put("agentAssistantMessageId", String.valueOf(turn.assistantMessageId()));
        try {
            return agentChatService.retrieveKnowledge(message, turn.context());
        } finally {
            restoreMdcValue("agentTraceId", previousTraceId);
            restoreMdcValue("agentConversationId", previousConversationId);
            restoreMdcValue("agentUserMessageId", previousUserMessageId);
            restoreMdcValue("agentAssistantMessageId", previousAssistantMessageId);
        }
    }

    private void restoreMdcValue(String key, String value) {
        if (value == null) MDC.remove(key);
        else MDC.put(key, value);
    }

    private void logKnowledgeDecision(String endpoint, String traceId, String message,
                                     IAgentConversationService.ConversationTurn turn,
                                     boolean explicitHandoff, List<KnowledgeFragment> knowledge, long startedAt) {
        String reason = explicitHandoff ? "explicit_handoff"
            : knowledge == null || knowledge.isEmpty() ? "no_reliable_knowledge" : "knowledge_hit";
        String candidates = knowledge == null ? "" : knowledge.stream()
            .map(fragment -> fragment.id() + "@" + String.format(java.util.Locale.ROOT, "%.4f", fragment.score()))
            .collect(java.util.stream.Collectors.joining(","));
        String version = knowledge == null || knowledge.isEmpty() ? null : knowledge.get(0).documentVersion();
        log.info("客服检索分流 endpoint={} traceId={} queryHash={} conversationId={} userMessageId={} assistantMessageId={} decision={} reason={} knowledgeVersion={} matchCount={} candidates={} elapsedMs={}",
            endpoint, traceId, shortHash(message), turn.conversationId(), turn.userMessageId(), turn.assistantMessageId(),
            "knowledge_hit".equals(reason) ? "continue_ai" : "handoff", reason, version,
            knowledge == null ? 0 : knowledge.size(), candidates, (System.nanoTime() - startedAt) / 1_000_000L);
    }

    private void logKnowledgeRetrievalFailure(String endpoint, String traceId, String message,
                                              IAgentConversationService.ConversationTurn turn,
                                              RuntimeException exception, long startedAt) {
        log.warn("客服检索分流 endpoint={} traceId={} queryHash={} conversationId={} userMessageId={} assistantMessageId={} decision=handoff reason=retrieval_error failureType={} elapsedMs={}",
            endpoint, traceId, shortHash(message), turn.conversationId(), turn.userMessageId(), turn.assistantMessageId(),
            exception.getClass().getSimpleName(), (System.nanoTime() - startedAt) / 1_000_000L);
    }

    private void logKnowledgeHandoffTerminal(String endpoint, String traceId,
                                             IAgentConversationService.ConversationTurn turn, String reason) {
        log.info("客服请求终态 endpoint={} traceId={} conversationId={} userMessageId={} assistantMessageId={} state=human_handoff reason={}",
            endpoint, traceId, turn.conversationId(), turn.userMessageId(), turn.assistantMessageId(), reason);
    }

    private String shortHash(String value) {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest((value == null ? "" : value).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest, 0, 6);
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 不可用", exception);
        }
    }

    private String classifyModelFailure(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof TimeoutException) return "timeout";
            if (current instanceof WebClientResponseException responseException) {
                return "http_" + responseException.getStatusCode().value();
            }
            if (current instanceof WebClientRequestException) return "transport";
            if (current instanceof IOException) return "io";
            Throwable cause = current.getCause();
            if (cause == current) break;
            current = cause;
        }
        return exception.getClass().getSimpleName();
    }

    @Operation(summary = "查询当天 AI 会话", description = "按北京时间返回当前车主当天最后活跃的 AI 会话及已完成消息，不创建空会话")
    @GetMapping("/conversations/today")
    public Result<AgentTodayConversationVO> todayConversation() {
        return Result.success(conversationService.getTodayConversation(getRequiredDistUserId()));
    }

    @Operation(summary = "按会话 ID 查询 AI 历史", description = "校验会话归属后返回该车主会话中的已完成 AI 消息，支持跨天恢复")
    @GetMapping("/conversations/{conversationId}")
    public Result<AgentTodayConversationVO> conversation(@org.springframework.web.bind.annotation.PathVariable String conversationId) {
        try {
            UUID.fromString(conversationId);
        } catch (IllegalArgumentException exception) {
            throw new com.ruoyi.common.exception.ServiceException("会话标识格式不正确");
        }
        return Result.success(conversationService.getConversation(getRequiredDistUserId(), conversationId));
    }

    /** 区分模型调用链路错误与本地业务错误，参数校验、数据库异常不按模型故障转人工。 */
    private boolean isModelTransportFailure(Throwable exception) {
        if (isClientDisconnect(exception)) {
            return false;
        }
        Throwable current = exception;
        while (current != null) {
            if (current instanceof WebClientRequestException
                || current instanceof TimeoutException
                || current instanceof IOException) {
                return true;
            }
            if (current instanceof WebClientResponseException responseException
                && responseException.getStatusCode().is5xxServerError()) {
                return true;
            }
            Throwable cause = current.getCause();
            if (cause == current) {
                break;
            }
            current = cause;
        }
        return false;
    }

    /** 网络连接错误和服务端 5xx 可重试；模型无响应超时及 4xx 配置错误应直接转人工。 */
    private boolean isRetryableModelTransportFailure(Throwable exception) {
        if (isClientDisconnect(exception)) return false;
        Throwable current = exception;
        while (current != null) {
            if (current instanceof WebClientRequestException || current instanceof IOException) return true;
            if (current instanceof WebClientResponseException responseException
                && responseException.getStatusCode().is5xxServerError()) return true;
            if (current instanceof TimeoutException) return false;
            Throwable cause = current.getCause();
            if (cause == current) break;
            current = cause;
        }
        return false;
    }

    /** 模型请求失败（含供应商 4xx）统一转入人工，避免客户端只收到失败气泡。 */
    private boolean isModelFailure(Throwable exception) {
        if (isModelTransportFailure(exception)) return true;
        Throwable current = exception;
        while (current != null) {
            if (current instanceof WebClientResponseException responseException
                && responseException.getStatusCode().is4xxClientError()) return true;
            Throwable cause = current.getCause();
            if (cause == current) break;
            current = cause;
        }
        return false;
    }

    /** 客户端主动离开页面时，不能按模型故障转人工，也不能再次向已关闭响应写错误事件。 */
    private boolean isClientDisconnect(Throwable exception) {
        // WebClient 是服务端到模型供应商的出站连接。其 Connection reset 属于模型故障，
        // 不能仅凭异常消息误判为手机断开，否则本轮 SSE 会无终态地结束。
        Throwable current = exception;
        while (current != null) {
            if (current instanceof WebClientRequestException || current instanceof WebClientResponseException) {
                return false;
            }
            current = current.getCause();
        }
        current = exception;
        while (current != null) {
            String className = current.getClass().getName();
            String message = current.getMessage();
            if (className.contains("ClientAbortException")
                || className.contains("BrokenPipe")
                || (message != null && (message.toLowerCase(java.util.Locale.ROOT).contains("broken pipe")
                    || message.toLowerCase(java.util.Locale.ROOT).contains("connection reset")
                    || message.toLowerCase(java.util.Locale.ROOT).contains("socket closed")))) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private void releaseLock(AgentConversationLock.LockHandle lock) {
        if (lock != null) {
            lock.close();
        }
    }

}
