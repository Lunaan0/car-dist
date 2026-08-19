package com.ruoyi.agent.service;

import com.ruoyi.agent.model.vo.AgentMessageVo;
import com.ruoyi.agent.model.vo.HumanCustomerMessageVo;
import com.ruoyi.agent.model.vo.HumanCustomerSessionVo;
import com.ruoyi.agent.model.vo.HumanCustomerUnreadCountVo;
import com.ruoyi.agent.model.vo.HumanCustomerWsTicketVo;

import java.util.List;

/** 人工客服会话的领域边界，所有读写均在这里完成权限和会话状态校验。 */
public interface IHumanCustomerService {

    HumanCustomerSessionVo createOrReuseForOwner(Long ownerUserId, String aiConversationId, String content,
                                                 String clientMessageId);

    HumanCustomerSessionVo getCurrentForOwner(Long ownerUserId);

    HumanCustomerSessionVo getForOwner(Long ownerUserId, String sessionId);

    HumanCustomerSessionVo getForSalesman(Long salesmanUserId, String sessionId);

    List<HumanCustomerSessionVo> listForSalesman(Long salesmanUserId, String status);

    HumanCustomerUnreadCountVo unreadCountForSalesman(Long salesmanUserId);

    HumanCustomerUnreadCountVo unreadCountForOwner(Long ownerUserId);

    List<HumanCustomerMessageVo> listMessagesForOwner(Long ownerUserId, String sessionId, Long afterMessageId);

    List<HumanCustomerMessageVo> listMessagesForSalesman(Long salesmanUserId, String sessionId, Long afterMessageId);

    HumanCustomerSessionVo markSalesmanMessagesRead(Long salesmanUserId, String sessionId);

    HumanCustomerUnreadCountVo markOwnerMessagesRead(Long ownerUserId, String sessionId);

    List<AgentMessageVo> listAiHistoryForOwner(Long ownerUserId, String sessionId);

    List<AgentMessageVo> listAiHistoryForSalesman(Long salesmanUserId, String sessionId);

    HumanCustomerSessionVo accept(Long salesmanUserId, String sessionId);

    HumanCustomerSessionVo closeForOwner(Long ownerUserId, String sessionId);

    HumanCustomerSessionVo closeForSalesman(Long salesmanUserId, String sessionId);

    HumanCustomerMessageVo sendOwnerMessage(Long ownerUserId, String sessionId, String content, String clientMessageId);

    HumanCustomerMessageVo sendSalesmanMessage(Long salesmanUserId, String sessionId, String content, String clientMessageId);

    HumanCustomerWsTicketVo createWsTicket(Long userId, String participantType);

    WsPrincipal consumeWsTicket(String ticket);

    /** 定期关闭已接入后长期无消息的会话，待接入会话必须保留到人工明确处理。 */
    void expireIdleSessions();

    /** 通知刚刚超过专属业务员等待时限的会话，使在线业务员刷新公共接入列表。 */
    void notifyExpiredAssignedSessions();

    record WsPrincipal(Long userId, String participantType) {
    }
}
