package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 营销主管门店申请、审核、签约和开通状态。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "营销主管加入门店与合同状态")
public class AppMarketingManagerApplicationVO {
    @Schema(description = "not_qualified/qualified/pending_store_review/rejected/approved_pending_contract/pending_contract/effective")
    private String status;
    private String statusText;
    private Integer qualifiedOrderCount;
    private Integer targetOrderCount;
    private Boolean canSelectStore;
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
