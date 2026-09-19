package com.ruoyi.ai.service;

import com.ruoyi.ai.entity.vo.AgentMessageVO;
import com.ruoyi.ai.entity.vo.HumanCustomerMessageVO;
import com.ruoyi.ai.entity.vo.HumanCustomerSessionVO;
import com.ruoyi.ai.entity.vo.HumanCustomerUnreadCountVO;
import com.ruoyi.ai.entity.vo.HumanCustomerWsTicketVO;

import java.util.List;

/** 人工客服会话的领域边界，所有读写均在这里完成权限和会话状态校验。 */
public interface IHumanCustomerService {

    HumanCustomerSessionVO createOrReuseForOwner(Long ownerUserId, String aiConversationId, String content,
                                                 String clientMessageId);

    HumanCustomerSessionVO getCurrentForOwner(Long ownerUserId);

    HumanCustomerSessionVO getForOwner(Long ownerUserId, String sessionId);

    HumanCustomerSessionVO getForSalesman(Long salesmanUserId, String sessionId);

    List<HumanCustomerSessionVO> listForSalesman(Long salesmanUserId, String status);

    HumanCustomerUnreadCountVO unreadCountForSalesman(Long salesmanUserId);

    HumanCustomerUnreadCountVO unreadCountForOwner(Long ownerUserId);

    List<HumanCustomerMessageVO> listMessagesForOwner(Long ownerUserId, String sessionId, Long afterMessageId);

    List<HumanCustomerMessageVO> listMessagesForSalesman(Long salesmanUserId, String sessionId, Long afterMessageId);

    HumanCustomerSessionVO markSalesmanMessagesRead(Long salesmanUserId, String sessionId);

    HumanCustomerUnreadCountVO markOwnerMessagesRead(Long ownerUserId, String sessionId);

    List<AgentMessageVO> listAiHistoryForOwner(Long ownerUserId, String sessionId);

    List<AgentMessageVO> listAiHistoryForSalesman(Long salesmanUserId, String sessionId);

    HumanCustomerSessionVO accept(Long salesmanUserId, String sessionId);

    HumanCustomerSessionVO closeForOwner(Long ownerUserId, String sessionId);

    HumanCustomerSessionVO closeForSalesman(Long salesmanUserId, String sessionId);

    HumanCustomerMessageVO sendOwnerMessage(Long ownerUserId, String sessionId, String content, String clientMessageId);

    HumanCustomerMessageVO sendSalesmanMessage(Long salesmanUserId, String sessionId, String content, String clientMessageId);

    HumanCustomerWsTicketVO createWsTicket(Long userId, String participantType);

    WsPrincipal consumeWsTicket(String ticket);

    /** 定期关闭已接入后长期无消息的会话，待接入会话必须保留到人工明确处理。 */
    void expireIdleSessions();

    /** 通知刚刚超过专属业务员等待时限的会话，使在线业务员刷新公共接入列表。 */
    void notifyExpiredAssignedSessions();

    record WsPrincipal(Long userId, String participantType) {
    }
}
