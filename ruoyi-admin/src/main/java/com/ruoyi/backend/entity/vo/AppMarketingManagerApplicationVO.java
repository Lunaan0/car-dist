package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 营销主管门店申请、审核和生效状态；合同字段仅用于旧客户端只读兼容。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "营销主管加入门店与审核生效状态")
public class AppMarketingManagerApplicationVO {
    @Schema(description = "not_qualified/qualified/pending_store_review/rejected/effective")
    private String status;
    private String statusText;
    private Integer qualifiedOrderCount;
    private Integer targetOrderCount;
    private Boolean canSelectStore;
    /** 审核通过且主管任职有效时为 true，前端据此开放团队管理入口。 */
    private Boolean canViewTeam;
    /** 旧客户端兼容字段，新流程固定为 false。 */
    private Boolean canSignContract;
    private Long companyId;
    private String companyName;
    private Long storeId;
    private String storeName;
    private String storeLocation;
    private String rejectReason;
    private Long contractRecordId;
    private String contractStatus;
    private String contractTitle;
}
