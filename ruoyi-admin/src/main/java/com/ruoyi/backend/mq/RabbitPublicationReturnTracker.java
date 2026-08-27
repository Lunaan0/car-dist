package com.ruoyi.backend.mq;

import org.springframework.amqp.core.Message;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.Set;

/** 在 RabbitTemplate Return 回调线程与发布线程之间传递 mandatory return 结果。 */
@Component
public class RabbitPublicationReturnTracker {
    private final ConcurrentMap<String, String> returned = new ConcurrentHashMap<>();
    private final Set<String> activePublications = ConcurrentHashMap.newKeySet();

    /** 在发送前登记，避免迟到的 Return 回调为已经结束的发布尝试留下无界诊断记录。 */
    public void begin(String publicationId) {
        if (publicationId != null) {
            returned.remove(publicationId);
            activePublications.add(publicationId);
        }
    }

    public void mark(Message message, String reason) {
        Object id = message.getMessageProperties().getHeaders().get("x-publication-id");
        if (id != null && activePublications.contains(String.valueOf(id))) {
            returned.put(String.valueOf(id), reason == null ? "RabbitMQ returned" : reason);
        }
    }

    public String get(String publicationId) {
        return returned.get(publicationId);
    }

    public void remove(String publicationId) {
        returned.remove(publicationId);
        activePublications.remove(publicationId);
    }
}
