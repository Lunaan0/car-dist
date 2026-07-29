package com.ruoyi.agent.controller;

import com.ruoyi.agent.service.IAgentChatService;
import com.ruoyi.agent.service.IAgentConversationService;
import com.ruoyi.agent.service.AgentConversationLock;
import com.ruoyi.agent.model.dto.AgentChatRequest;
import com.ruoyi.agent.model.vo.AgentChatResponse;
import com.ruoyi.agent.model.vo.AgentStreamResponseVo;
import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;
import com.ruoyi.common.core.domain.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.SignalType;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** 智能助手基础连通性测试接口。 */
@Tag(name = "智能助手", description = "智能助手基础对话接口")
@RestController
@RequestMapping("/app/agent")
public class AgentChatController {

    private static final int MAX_MESSAGE_LENGTH = 2000;

    private final IAgentChatService agentChatService;
    private final IAgentConversationService conversationService;
    private final AgentConversationLock conversationLock;

    public AgentChatController(IAgentChatService agentChatService,
                               IAgentConversationService conversationService,
                               AgentConversationLock conversationLock) {
        this.agentChatService = agentChatService;
        this.conversationService = conversationService;
        this.conversationLock = conversationLock;
    }

    /**
     * 小程序当前的请求客户端不能消费 SSE 增量，因此在保留流式接口的同时提供完整回复接口。
     * 每次请求仍复用与流式接口一致的会话打开、上下文恢复和消息落库流程，避免两种客户端产生不同的对话记忆。
     */
    @PostMapping("/chat")
    public Result<AgentChatResponse> chat(@RequestBody AgentChatRequest request) {
        String message = request == null ? null : request.message();
        String conversationId = request == null ? null : request.conversationId();
        validateRequest(message, conversationId);

        Long userId = getRequiredDistUserId();
        AgentConversationLock.LockHandle lock = conversationId == null || conversationId.isBlank()
            ? null : conversationLock.acquireConversation(conversationId);
        IAgentConversationService.ConversationTurn turn = null;
        try {
            turn = conversationService.openTurn(userId, conversationId, message);
            // 模型内部仍按流式生成；这里汇总后返回，兼容 uni.request 的普通 JSON 响应能力。
            String content = agentChatService.streamChat(message, turn.context(), turn.profile(), turn.memorySummary())
                .collectList()
                .map(parts -> String.join("", parts))
                .block();
            conversationService.completeAssistant(turn.conversationId(), userId, turn.userMessageId(), content);
            return Result.success(new AgentChatResponse(turn.conversationId(), content));
        } catch (RuntimeException exception) {
            if (turn != null) {
                conversationService.failAssistant(turn.conversationId(), userId, turn.userMessageId(), "");
            }
            throw exception;
        } finally {
            releaseLock(lock);
        }
    }

    /**
     * 客户端按片段接收模型输出。RAG 检索会在订阅流前完成，保证同一轮回答始终使用同一批知识上下文。
     */
    @GetMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<AgentStreamResponseVo>> stream(@RequestParam String message, @RequestParam(required = false) String conversationId) {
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
                AgentStreamResponseVo.error(resolveRequestErrorMessage(exception), conversationId)).event("error").build());
        }
        return Flux.defer(() -> {
            // 新建会话尚无共享 ID，无需互斥；续聊期间锁覆盖整个 SSE 生命周期。
            AgentConversationLock.LockHandle lock = conversationId == null || conversationId.isBlank()
                ? null : conversationLock.acquireConversation(conversationId);
            IAgentConversationService.ConversationTurn turn;
            try {
                turn = conversationService.openTurn(userId, conversationId, message);
            } catch (RuntimeException exception) {
                releaseLock(lock);
                return Flux.error(exception);
            }
            StringBuilder answer = new StringBuilder();
            AtomicBoolean terminalStateSaved = new AtomicBoolean(false);
            return agentChatService.streamChat(message, turn.context(), turn.profile(), turn.memorySummary())
                .doOnNext(answer::append)
                .map(content -> ServerSentEvent.builder(AgentStreamResponseVo.delta(content, turn.conversationId())).event("message").build())
                // 正常完成事件与最后一个增量事件分开，前端不必通过空字符串猜测流是否结束。
                .doOnComplete(() -> {
                    conversationService.completeAssistant(turn.conversationId(), userId, turn.userMessageId(), answer.toString());
                    terminalStateSaved.set(true);
                })
                .concatWith(Mono.just(ServerSentEvent.builder(AgentStreamResponseVo.complete(turn.conversationId())).event("complete").build()))
                .onErrorResume(exception -> {
                    if (terminalStateSaved.compareAndSet(false, true)) {
                        conversationService.failAssistant(turn.conversationId(), userId, turn.userMessageId(), answer.toString());
                    }
                    return Flux.just(ServerSentEvent.builder(AgentStreamResponseVo.error("智能客服暂时无法响应，请稍后重试", turn.conversationId())).event("error").build());
                })
                .doFinally(signalType -> {
                    try {
                        if (signalType == SignalType.CANCEL && terminalStateSaved.compareAndSet(false, true)) {
                            conversationService.cancelAssistant(turn.conversationId(), userId, turn.userMessageId(), answer.toString());
                        }
                    } finally {
                        // 无论取消状态落库是否成功，都必须释放分布式锁，避免会话被阻塞到 TTL 到期。
                        releaseLock(lock);
                    }
                });
        }).onErrorResume(exception -> Flux.just(ServerSentEvent.builder(
            AgentStreamResponseVo.error(resolveRequestErrorMessage(exception), conversationId)).event("error").build()));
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

    private void releaseLock(AgentConversationLock.LockHandle lock) {
        if (lock != null) {
            lock.close();
        }
    }

}
