package com.ruoyi.agent.model;

import java.io.Serializable;

/** 用户级客服档案，Redis 长期保存但不包含敏感身份和资金信息。 */
public record AgentUserProfile(Long userId, String username, String promotionCode) implements Serializable {
}
