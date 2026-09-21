package com.ruoyi.ai.controller;

import com.ruoyi.ai.service.IAgentChatService;
import com.ruoyi.ai.service.IAgentConversationService;
import com.ruoyi.ai.utils.AgentConversationLock;
import com.ruoyi.ai.service.IHumanCustomerService;
import com.ruoyi.ai.entity.dto.AgentChatRequestDTO;
import com.ruoyi.ai.entity.vo.AgentChatVO;
import com.ruoyi.ai.entity.vo.AgentStreamResponseVO;
import com.ruoyi.ai.entity.vo.AgentTodayConversationVO;
import static com.ruoyi.server.utils.AppSecurityUtils.getRequiredDistUserId;
import com.ruoyi.common.core.domain.Result;
import io.swagger.v3.oas.annotations.tags.Tag;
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

import java.io.IOException;
import java.time.Duration;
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
     * 小程序当前的请求客户端不能消费 SSE 增量，因此在保留流式接口的同时提供完整回复接口。
     * 每次请求仍复用与流式接口一致的会话打开、上下文恢复和消息落库流程，避免两种客户端产生不同的对话记忆。
     */
    @PostMapping("/chat")
    public Result<AgentChatVO> chat(@RequestBody AgentChatRequestDTO request) {
        String message = request == null ? null : request.message();
        String conversationId = request == null ? null : request.conversationId();
        validateRequest(message, conversationId);

        Long userId = getRequiredDistUserId();
        AgentConversationLock.LockHandle lock = conversationLock.acquireUserConversation(userId);
        IAgentConversationService.ConversationTurn turn = null;
        try {
            turn = conversationService.openTurn(userId, conversationId, message);
            if (agentChatService.isExplicitHumanHandoff(message)
                || agentChatService.requiresHumanHandoff(message, turn.context())) {
                var humanSession = humanCustomerService.createOrReuseForOwner(userId, turn.conversationId(), message, null);
                conversationService.completeAssistant(turn.conversationId(), userId, turn.userMessageId(),
                    turn.assistantMessageId(), HUMAN_HANDOFF_CONTENT);
                return Result.success(AgentChatVO.handoff(turn.conversationId(), HUMAN_HANDOFF_CONTENT, humanSession.id()));
            }
            // 模型内部仍按流式生成；这里汇总后返回，兼容 uni.request 的普通 JSON 响应能力。
            String content = agentChatService.streamChat(message, turn.context(), turn.profile(), turn.memorySummary())
                // 普通接口没有已输出片段，模型连接抖动时允许进行一次短暂重试。
                .retryWhen(Retry.backoff(1, Duration.ofMillis(500)).filter(this::isModelTransportFailure))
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
            if (turn != null && isModelTransportFailure(exception)) {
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
    public Flux<ServerSentEvent<AgentStreamResponseVO>> stream(@RequestParam String message, @RequestParam(required = false) String conversationId) {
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
            final boolean requiresHumanHandoff;
            try {
                requiresHumanHandoff = agentChatService.isExplicitHumanHandoff(message)
                    || agentChatService.requiresHumanHandoff(message, turn.context());
            } catch (RuntimeException exception) {
                releaseLock(lock);
                return Flux.error(exception);
            }
            if (requiresHumanHandoff) {
                try {
                    var humanSession = humanCustomerService.createOrReuseForOwner(userId, turn.conversationId(), message, null);
                    conversationService.completeAssistant(turn.conversationId(), userId, turn.userMessageId(),
                        turn.assistantMessageId(), HUMAN_HANDOFF_CONTENT);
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
            StringBuilder answer = new StringBuilder();
            AtomicBoolean terminalStateSaved = new AtomicBoolean(false);
            AtomicLong sequence = new AtomicLong(0L);
            // 延迟创建模型流，保证模型客户端在订阅阶段抛出的异常也能进入统一状态收尾和锁释放逻辑。
            return Flux.defer(() -> agentChatService.streamChat(
                    message, turn.context(), turn.profile(), turn.memorySummary()))
                /*
                 * 只允许在模型尚未输出任何片段时重试。流式输出一旦已经交给客户端，再重试会造成重复文本；
                 * 此时应直接转人工，让业务员继续确认问题而不是让车主看到不完整的 AI 回答。
                 */
                .retryWhen(Retry.backoff(1, Duration.ofMillis(500))
                    .filter(exception -> answer.isEmpty() && isModelTransportFailure(exception)))
                .filter(content -> content != null && !content.isEmpty()
                    && !"[DONE]".equalsIgnoreCase(content.trim()))
                .doOnNext(answer::append)
                .map(content -> ServerSentEvent.builder(AgentStreamResponseVO.delta(content, turn.conversationId(),
                    turn.assistantMessageId(), sequence.incrementAndGet())).event("message").build())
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
                    log.debug("AI 对话流结束，conversationId={}, userMessageId={}, assistantMessageId={}, contentLength={}",
                        turn.conversationId(), turn.userMessageId(), turn.assistantMessageId(), completedContent.length());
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
                        log.debug("AI 对话客户端已断开，停止继续写入，conversationId={}, userMessageId={}, assistantMessageId={}",
                            turn.conversationId(), turn.userMessageId(), turn.assistantMessageId());
                        return Flux.empty();
                    }
                    if (isModelTransportFailure(exception)) {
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
                    return Flux.just(ServerSentEvent.builder(AgentStreamResponseVO.error("智能客服暂时无法响应，请稍后重试",
                        turn.conversationId(), turn.assistantMessageId())).event("error").build());
                })
                .doFinally(signalType -> {
                    try {
                        if (signalType == SignalType.CANCEL && terminalStateSaved.compareAndSet(false, true)) {
                            conversationService.cancelAssistant(turn.conversationId(), userId, turn.userMessageId(),
                                turn.assistantMessageId(), answer.toString());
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

    /**
     * 仅将模型调用链路的可恢复传输错误降级到人工客服，不能把参数校验、数据库等本地业务错误误判为模型故障。
     */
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

    /** 客户端主动离开页面时，不能按模型故障转人工，也不能再次向已关闭响应写错误事件。 */
    private boolean isClientDisconnect(Throwable exception) {
        Throwable current = exception;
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
