package com.ruoyi.ai.model.vo;

import java.util.List;

/** 售车门店工具的受控返回结果。 */
public record AgentStoreQueryVO(boolean success,
                                boolean exists,
                                int totalCount,
                                String message,
                                List<com.ruoyi.ai.model.vo.AgentStoreInfo> stores) {
}
