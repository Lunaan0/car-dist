package com.ruoyi.agent.model.vo;

import java.util.List;

/** 售车门店工具的受控返回结果。 */
public record AgentStoreQueryResult(boolean success,
                                    boolean exists,
                                    int totalCount,
                                    String message,
                                    List<AgentStoreInfo> stores) {
}
