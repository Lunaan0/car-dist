package com.ruoyi.agent.websocket;

import com.ruoyi.agent.model.event.HumanCustomerSessionEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** 将已提交的人工客服会话事件转发给当前实例内的在线客户端。 */
@Component
@RequiredArgsConstructor
public class HumanCustomerSessionEventListener {

    private final HumanCustomerRealtimeNotifier realtimeNotifier;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onSessionChanged(HumanCustomerSessionEvent event) {
        realtimeNotifier.notify(event);
    }
}
