package com.ruoyi.backend.entity.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import java.time.LocalDateTime;
import java.util.List;

/** 金额统一为分；预览令牌冻结选单集合，确认不能重新执行动态筛选。 */
@Data
public class TeamDividendRequest {
    private Integer pageNum = 1;
    private Integer pageSize = 20;
    /** 后台财务筛选使用收益记录中的代理名称快照；APP 汇总仍可通过用户 ID 内部调用。 */
    @JsonIgnore
    private Long beneficiaryUserId;
    private String beneficiaryName;
    private String roleLevel;
    private String sourceType;
    private String storeName;
    private String allocationStatus;
    private LocalDateTime beginTime;
    private LocalDateTime endTime;
    private List<Long> allocationIds;
    private String previewToken;
    private String requestId;
    private Long version;
    private String reason;
    private List<Amount> amounts;

    @Data
    public static class Amount {
        private Long itemId;
        private Long beneficiaryUserId;
        private String roleLevel;
        private Long actualAmountCents;
        /** 相对规则自动税额的人工修正，非零时必须具备核税修正权限。 */
        private Long taxAdjustmentCents;
        /** 兼容旧前端字段；新前端应使用 taxAdjustmentCents。 */
        private Long taxAmountCents;
    }
}
