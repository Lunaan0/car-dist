package com.ruoyi.ai.helper;

import com.ruoyi.ai.model.domain.AgentContextMessage;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 基于聊天模型生成会话长期记忆。
 *
 * <p>该服务只有一个实现和一个调用方，直接使用具体服务可以避免保留无扩展价值的单方法接口。
 * 摘要不用于向用户展示，只为下一轮对话保留已经确认的业务事实和用户诉求。</p>
 */
@Component
public class AgentConversationSummaryHelper {

    private static final String SUMMARY_SYSTEM_PROMPT = """
        你是汽车销售与车主服务系统的会话记忆整理器，不直接回答用户。
        请把“已有摘要”和“新增历史消息”合并为简洁、准确的中文长期记忆，最长 1200 个汉字。
        只保留会影响后续回答的事实：用户意向车型和版本、购车方式、预算或首付比例、所在城市或门店、订单或售后进度、已确认的业务结论、待确认事项。
        保留具体金额、日期、车型名称、规则条件等精确信息；不要编造、不要推断、不要加入客套话或向用户提问。
        使用以下固定栏目；没有内容的栏目省略：
        - 用户诉求
        - 车型与购车信息
        - 已确认结论
        - 待确认事项
        """;

    private final ChatClient chatClient;

    public AgentConversationSummaryHelper(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    /**
     * 将新增的历史消息合并到已有摘要中。
     *
     * @param existingSummary 已持久化的会话摘要，可为空
     * @param messages 本次需要归档的连续历史消息
     * @return 更新后的摘要；没有新增消息或模型返回空内容时保留原摘要
     */
    public String summarize(String existingSummary, List<AgentContextMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            return existingSummary;
        }
        String content = "已有摘要：\n"
            + (StringUtils.hasText(existingSummary) ? existingSummary : "（无）")
            + "\n\n新增历史消息：\n"
            + formatMessages(messages);
        String summary = chatClient.prompt()
            .system(SUMMARY_SYSTEM_PROMPT)
            .user(content)
            .call()
            .content();
        return StringUtils.hasText(summary) ? summary.trim() : existingSummary;
    }

    private String formatMessages(List<AgentContextMessage> messages) {
        StringBuilder builder = new StringBuilder();
        for (AgentContextMessage message : messages) {
            String role = "assistant".equals(message.role()) ? "客服" : "用户";
            builder.append('[').append(role).append("] ").append(message.content()).append('\n');
        }
        return builder.toString();
    }
}
